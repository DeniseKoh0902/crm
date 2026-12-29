package site.easy.to.build.crm.service.customer;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.CustomerLoginInfo;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.EmailTokenUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CustomerCsvServiceImpl implements CustomerCsvService {

    static final long MAX_BYTES = 2 * 1024 * 1024;
    static final String BAD_FILE = "Please upload a .csv file (at most 2 MB) with the header row: "
            + IMPORT_HEADER.replace(",", ", ") + ".";
    static final String NOT_UTF8 = "This file is not in UTF-8. In Excel, save it as \"CSV UTF-8 (Comma delimited)\".";
    static final String OPEN_QUOTE = "This file has an opening quote (\") that is never closed.";

    private static final List<String> COLUMNS = List.of(IMPORT_HEADER.split(","));
    private static final List<String> EXPORT_COLUMNS = List.of("customer ID", "name", "email", "phone", "address",
            "city", "state", "country", "position", "date created");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** Tells Excel that the file is UTF-8. */
    private static final String BOM = "\uFEFF";
    private static final int MAX_TEXT = 255;

    /** Checks an email with the same rule the Customer entity uses when it is saved. */
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private final CustomerService customerService;
    private final CustomerLoginInfoService customerLoginInfoService;
    private final UserService userService;
    private final AuthenticationUtils authenticationUtils;
    private final AuditLogService auditLogService;

    public CustomerCsvServiceImpl(CustomerService customerService, CustomerLoginInfoService customerLoginInfoService,
                                  UserService userService, AuthenticationUtils authenticationUtils,
                                  AuditLogService auditLogService) {
        this.customerService = customerService;
        this.customerLoginInfoService = customerLoginInfoService;
        this.userService = userService;
        this.authenticationUtils = authenticationUtils;
        this.auditLogService = auditLogService;
    }

    @Override
    @Transactional
    public ImportResult importCsv(MultipartFile file) {
        List<List<String>> rows = parse(readText(file));
        List<String> header = rows.isEmpty() ? List.of()
                : rows.get(0).stream().map(h -> h.trim().toLowerCase(Locale.ROOT)).toList();
        if (header.size() != COLUMNS.size() || !new HashSet<>(header).equals(new HashSet<>(COLUMNS))) {
            throw new IllegalArgumentException(BAD_FILE);
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        User manager = userService.findById(authenticationUtils.getLoggedInUserId(authentication));
        Set<String> existingEmails = customerService.findAll().stream()
                .filter(c -> c.getEmail() != null)
                .map(c -> c.getEmail().trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        Set<String> emailsInFile = new HashSet<>();
        List<ImportResult.RejectedRow> rejected = new ArrayList<>();
        int total = 0;

        for (int i = 1; i < rows.size(); i++) {
            List<String> cells = rows.get(i);
            if (cells.stream().allMatch(String::isBlank)) {
                continue;
            }
            total++;
            Map<String, String> row = new HashMap<>();
            for (int c = 0; c < header.size() && c < cells.size(); c++) {
                row.put(header.get(c), clean(cells.get(c)));
            }
            String email = row.getOrDefault("email", "");
            String reason = cells.size() != header.size()
                    ? "expected " + header.size() + " columns but found " + cells.size()
                    : findProblem(row, existingEmails, emailsInFile);
            if (!email.isEmpty()) {
                emailsInFile.add(email.toLowerCase(Locale.ROOT));
            }
            if (reason != null) {
                rejected.add(new ImportResult.RejectedRow(i + 1, email, reason));
            } else {
                saveCustomer(row, manager);
            }
        }

        int imported = total - rejected.size();
        auditLogService.record(authentication, "IMPORT_CSV", "-", "Imported " + imported
                + (imported == 1 ? " customer" : " customers") + " from " + file.getOriginalFilename()
                + " (" + rejected.size() + " rejected)");
        return new ImportResult(total, imported, rejected);
    }

    @Override
    @Transactional
    public byte[] exportCsv() {
        List<Customer> customers = customerService.findAll();
        StringBuilder csv = new StringBuilder(BOM);
        appendRow(csv, EXPORT_COLUMNS);
        for (Customer c : customers) {
            appendRow(csv, Arrays.asList(String.valueOf(c.getCustomerId()), c.getName(), c.getEmail(), c.getPhone(),
                    c.getAddress(), c.getCity(), c.getState(), c.getCountry(), c.getPosition(),
                    c.getCreatedAt() == null ? "" : c.getCreatedAt().format(DATE_TIME)));
        }
        auditLogService.record(SecurityContextHolder.getContext().getAuthentication(), "EXPORT_CSV", "-",
                "Exported " + customers.size() + (customers.size() == 1 ? " customer" : " customers"));
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Checks the file (UC-4 step 4) and returns its text. */
    private static String readText(MultipartFile file) {
        String name = file == null ? null : file.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".csv") || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException(BAD_FILE);
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            return text.startsWith(BOM) ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException(NOT_UTF8, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The first rule the row breaks (UC-4 step 5), or null if the row is valid. */
    private static String findProblem(Map<String, String> row, Set<String> existingEmails, Set<String> emailsInFile) {
        String email = row.get("email");
        if (row.get("name").isEmpty()) {
            return "name is required";
        }
        if (email.isEmpty()) {
            return "email is required";
        }
        for (String column : COLUMNS) {
            if (!column.equals("phone") && row.get(column).length() > MAX_TEXT) {
                return column + " is longer than " + MAX_TEXT + " characters";
            }
        }
        if (!VALIDATOR.validateValue(Customer.class, "email", email).isEmpty()) {
            return "invalid email format";
        }
        if (existingEmails.contains(email.toLowerCase(Locale.ROOT))) {
            return "email is already used by an existing customer";
        }
        if (emailsInFile.contains(email.toLowerCase(Locale.ROOT))) {
            return "email is repeated in this file";
        }
        if (row.get("country").isEmpty()) {
            return "country is required";
        }
        if (!row.get("phone").matches("[0-9 +-]{0,20}")) {
            return "phone can only have digits, spaces, + and -, at most 20 characters";
        }
        return null;
    }

    /** Saves the customer with a login that has no password yet, the same as the Create customer page. */
    private void saveCustomer(Map<String, String> row, User manager) {
        CustomerLoginInfo login = new CustomerLoginInfo();
        login.setEmail(row.get("email"));
        login.setToken(EmailTokenUtils.generateToken());
        login.setPasswordSet(false);
        CustomerLoginInfo savedLogin = customerLoginInfoService.save(login);

        Customer customer = new Customer();
        customer.setName(row.get("name"));
        customer.setEmail(row.get("email"));
        customer.setPhone(row.get("phone"));
        customer.setAddress(row.get("address"));
        customer.setCity(row.get("city"));
        customer.setState(row.get("state"));
        customer.setCountry(row.get("country"));
        customer.setPosition(row.get("position"));
        customer.setUser(manager);
        customer.setCreatedAt(LocalDateTime.now());
        customer.setCustomerLoginInfo(savedLogin);
        savedLogin.setCustomer(customerService.save(customer));
    }

    /** Trims a cell and removes the apostrophe that {@link #exportCsv()} puts before =, +, - and @. */
    private static String clean(String cell) {
        String value = cell.trim();
        return value.length() > 1 && value.charAt(0) == '\'' && isFormulaStart(value.charAt(1))
                ? value.substring(1) : value;
    }

    private static boolean isFormulaStart(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@';
    }

    private static void appendRow(StringBuilder csv, List<String> values) {
        csv.append(values.stream().map(CustomerCsvServiceImpl::cell).collect(Collectors.joining(","))).append("\r\n");
    }

    private static String cell(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && isFormulaStart(v.charAt(0))) {
            v = "'" + v;
        }
        return v.matches("(?s).*[\",\\r\\n].*") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }

    /** Splits CSV text into rows. A quoted cell may contain commas, line breaks and doubled quotes. */
    static List<List<String>> parse(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c != '"') {
                    cell.append(c);
                } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = false;
                }
            } else if (c == '"' && cell.toString().isBlank()) {
                cell.setLength(0);
                quoted = true;
            } else if (c == ',') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(cell.toString());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException(OPEN_QUOTE);
        }
        if (!row.isEmpty() || cell.length() > 0) {
            row.add(cell.toString());
            rows.add(row);
        }
        return rows;
    }
}
