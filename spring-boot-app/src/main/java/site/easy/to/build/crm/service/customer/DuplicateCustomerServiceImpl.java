package site.easy.to.build.crm.service.customer;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.CustomerLoginInfo;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.settings.ContractEmailSettingsService;
import site.easy.to.build.crm.service.settings.LeadEmailSettingsService;
import site.easy.to.build.crm.service.settings.TicketEmailSettingsService;
import site.easy.to.build.crm.service.ticket.TicketService;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

@Service
public class DuplicateCustomerServiceImpl implements DuplicateCustomerService {

    /** The ways two customers can match, strongest first. */
    private enum Match {
        EMAIL("Same email", c -> normalizeEmail(c.getEmail())),
        PHONE("Same phone", c -> normalizePhone(c.getPhone())),
        NAME("Same name", c -> normalizeName(c.getName()));

        final String reason;
        final Function<Customer, String> key;

        Match(String reason, Function<Customer, String> key) {
            this.reason = reason;
            this.key = key;
        }
    }

    /** The customer fields a manager can choose between when merging. */
    private enum MergeField {
        NAME("Name", Customer::getName, Customer::setName),
        EMAIL("Email", Customer::getEmail, Customer::setEmail),
        PHONE("Phone", Customer::getPhone, Customer::setPhone),
        POSITION("Position", Customer::getPosition, Customer::setPosition),
        ADDRESS("Address", Customer::getAddress, Customer::setAddress),
        CITY("City", Customer::getCity, Customer::setCity),
        STATE("State", Customer::getState, Customer::setState),
        COUNTRY("Country", Customer::getCountry, Customer::setCountry),
        DESCRIPTION("Description", Customer::getDescription, Customer::setDescription),
        TWITTER("Twitter", Customer::getTwitter, Customer::setTwitter),
        FACEBOOK("Facebook", Customer::getFacebook, Customer::setFacebook),
        YOUTUBE("YouTube", Customer::getYoutube, Customer::setYoutube);

        final String label;
        final Function<Customer, String> getter;
        final BiConsumer<Customer, String> setter;

        MergeField(String label, Function<Customer, String> getter, BiConsumer<Customer, String> setter) {
            this.label = label;
            this.getter = getter;
            this.setter = setter;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final CustomerService customerService;
    private final CustomerLoginInfoService customerLoginInfoService;
    private final LeadService leadService;
    private final TicketService ticketService;
    private final ContractService contractService;
    private final LeadEmailSettingsService leadEmailSettingsService;
    private final TicketEmailSettingsService ticketEmailSettingsService;
    private final ContractEmailSettingsService contractEmailSettingsService;
    private final AuditLogService auditLogService;

    public DuplicateCustomerServiceImpl(CustomerService customerService, CustomerLoginInfoService customerLoginInfoService,
                                        LeadService leadService, TicketService ticketService, ContractService contractService,
                                        LeadEmailSettingsService leadEmailSettingsService,
                                        TicketEmailSettingsService ticketEmailSettingsService,
                                        ContractEmailSettingsService contractEmailSettingsService,
                                        AuditLogService auditLogService) {
        this.customerService = customerService;
        this.customerLoginInfoService = customerLoginInfoService;
        this.leadService = leadService;
        this.ticketService = ticketService;
        this.contractService = contractService;
        this.leadEmailSettingsService = leadEmailSettingsService;
        this.ticketEmailSettingsService = ticketEmailSettingsService;
        this.contractEmailSettingsService = contractEmailSettingsService;
        this.auditLogService = auditLogService;
    }

    @Override
    public List<DuplicateGroup> findDuplicates() {
        List<Customer> customers = customerService.findAll();
        if (customers.size() < 2) {
            throw new IllegalStateException("At least two customers are needed to check for duplicates.");
        }

        // Customers with the same normalised value match. Joining each match to one parent
        // puts A, B and C in one group when A matches B and B matches C.
        int[] parent = new int[customers.size()];
        Arrays.setAll(parent, i -> i);
        List<EnumSet<Match>> matches = new ArrayList<>();
        customers.forEach(c -> matches.add(EnumSet.noneOf(Match.class)));

        for (Match match : Match.values()) {
            Map<String, Integer> firstWithValue = new HashMap<>();
            for (int i = 0; i < customers.size(); i++) {
                String value = match.key.apply(customers.get(i));
                if (value.isEmpty()) {
                    continue;
                }
                Integer first = firstWithValue.putIfAbsent(value, i);
                if (first != null) {
                    matches.get(first).add(match);
                    matches.get(i).add(match);
                    parent[root(parent, i)] = root(parent, first);
                }
            }
        }

        Map<Integer, List<Integer>> groups = new LinkedHashMap<>();
        for (int i = 0; i < customers.size(); i++) {
            groups.computeIfAbsent(root(parent, i), k -> new ArrayList<>()).add(i);
        }
        return groups.values().stream()
                .filter(group -> group.size() > 1)
                .sorted(Comparator.comparing(group -> strongest(group, matches)))
                .map(group -> new DuplicateGroup(group.stream()
                        .map(i -> new DuplicateGroup.Member(customers.get(i),
                                matches.get(i).stream().map(m -> m.reason).toList()))
                        .toList()))
                .toList();
    }

    @Override
    public CustomerComparison compare(int firstId, int secondId) {
        Customer first = require(firstId);
        Customer second = require(secondId);
        List<CustomerComparison.Field> fields = Arrays.stream(MergeField.values()).map(f -> {
            String a = f.getter.apply(first);
            String b = f.getter.apply(second);
            boolean different = !Objects.requireNonNullElse(a, "").equals(Objects.requireNonNullElse(b, ""));
            return new CustomerComparison.Field(f.key(), f.label, a, b, different);
        }).toList();
        return new CustomerComparison(side(first), side(second), fields);
    }

    @Override
    @Transactional
    public void merge(int keepId, int removeId) {
        merge(keepId, removeId, Set.of());
    }

    @Override
    @Transactional
    public void merge(int keepId, int removeId, Set<String> fieldsFromRemoved) {
        if (keepId == removeId) {
            throw new IllegalArgumentException("Select two different customers to merge.");
        }
        require(keepId);
        require(removeId);
        // Moving the leads clears the loaded entities, so it is done before the customers are loaded for the changes below.
        int leads = leadService.moveToCustomer(removeId, keepId);
        Customer keep = require(keepId);
        Customer remove = require(removeId);

        for (MergeField field : MergeField.values()) {
            if (fieldsFromRemoved.contains(field.key())) {
                field.setter.accept(keep, field.getter.apply(remove));
            }
        }
        // The customer portal finds the customer by the login's email, so both must stay the same.
        CustomerLoginInfo keptLogin = keep.getCustomerLoginInfo();
        if (keptLogin != null && !Objects.equals(keptLogin.getEmail(), keep.getEmail())) {
            keptLogin.setEmail(keep.getEmail());
            customerLoginInfoService.save(keptLogin);
        }
        customerService.save(keep);

        int tickets = ticketService.moveToCustomer(remove, keep);
        int contracts = contractService.moveToCustomer(remove, keep);

        deleteWithLogin(remove);

        auditLogService.record(SecurityContextHolder.getContext().getAuthentication(), "MERGE_CUSTOMERS",
                "Customer #" + keepId,
                "Merged customer #" + removeId + " into #" + keepId + " (" + count(leads, "lead") + ", "
                        + count(tickets, "ticket") + ", " + count(contracts, "contract") + " moved)");
    }

    private void deleteWithLogin(Customer customer) {
        CustomerLoginInfo login = customer.getCustomerLoginInfo();
        if (login != null) {
            leadEmailSettingsService.deleteByCustomerId(login.getId());
            ticketEmailSettingsService.deleteByCustomerId(login.getId());
            contractEmailSettingsService.deleteByCustomerId(login.getId());
        }
        // The customer row points to the login row, so it has to go first.
        customerService.delete(customer);
        if (login != null) {
            customerLoginInfoService.delete(login);
        }
    }

    private CustomerComparison.Side side(Customer customer) {
        int id = customer.getCustomerId();
        return new CustomerComparison.Side(customer, leadService.getCustomerLeads(id).size(),
                ticketService.findCustomerTickets(id).size(), contractService.getCustomerContracts(id).size());
    }

    private Customer require(int customerId) {
        Customer customer = customerService.findById(customerId);
        if (customer == null) {
            throw new CustomerNotFoundException();
        }
        return customer;
    }

    private static Match strongest(List<Integer> group, List<EnumSet<Match>> matches) {
        return group.stream().flatMap(i -> matches.get(i).stream()).min(Comparator.naturalOrder()).orElseThrow();
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) {
            i = parent[i];
        }
        return i;
    }

    private static String count(int n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    static String normalizeEmail(String email) {
        return email == null ? "" : email.replaceAll("\\s", "").toLowerCase(Locale.ROOT);
    }

    /** Keeps the digits only and writes the Malaysian country code as 0: +60 12-345 6789 becomes 0123456789. */
    static String normalizePhone(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        return digits.startsWith("60") ? "0" + digits.substring(2) : digits;
    }

    static String normalizeName(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
