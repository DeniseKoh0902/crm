package site.easy.to.build.crm.service.contract;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractApproval;
import site.easy.to.build.crm.entity.ContractVersion;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.repository.ContractApprovalRepository;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.repository.ContractVersionRepository;
import site.easy.to.build.crm.repository.CustomerRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ContractVersionServiceImpl implements ContractVersionService {

    private static final String DRAFT = "draft";

    private final ContractVersionRepository versionRepository;
    private final ContractRepository contractRepository;
    private final ContractApprovalRepository approvalRepository;
    private final CustomerRepository customerRepository;

    public ContractVersionServiceImpl(ContractVersionRepository versionRepository, ContractRepository contractRepository,
                                      ContractApprovalRepository approvalRepository, CustomerRepository customerRepository) {
        this.versionRepository = versionRepository;
        this.contractRepository = contractRepository;
        this.approvalRepository = approvalRepository;
        this.customerRepository = customerRepository;
    }

    @Override
    public List<ContractVersion> history(int contractId) {
        return versionRepository.findByContractIdOrderByVersionNumberDesc(contractId);
    }

    @Override
    public List<VersionDifference> compare(int contractId, int firstVersion, int secondVersion) {
        if (firstVersion == secondVersion) {
            throw new IllegalArgumentException("Please choose two different versions.");
        }
        ContractVersion a = require(contractId, firstVersion);
        ContractVersion b = require(contractId, secondVersion);
        return List.of(
                new VersionDifference("Subject", text(a.getSubject()), text(b.getSubject())),
                new VersionDifference("Customer", customer(a), customer(b)),
                new VersionDifference("Amount (RM)", amount(a.getAmount()), amount(b.getAmount())),
                new VersionDifference("Start date", text(a.getStartDate()), text(b.getStartDate())),
                new VersionDifference("End date", text(a.getEndDate()), text(b.getEndDate())),
                new VersionDifference("Description", plainText(a.getDescription()), plainText(b.getDescription())));
    }

    @Override
    @Transactional
    public void restore(int contractId, int versionNumber) {
        Contract contract = contractRepository.findByContractId(contractId);
        if (contract == null) {
            throw new IllegalArgumentException("Contract not found.");
        }
        String oldStatus = contract.getStatus();
        if (!ContractApprovalServiceImpl.canEdit(oldStatus)) {
            throw new IllegalArgumentException("This contract cannot be changed in its current status.");
        }
        ContractVersion version = require(contractId, versionNumber);
        if (version.hasContentOf(contract)) {
            throw new IllegalArgumentException("The contract already has the content of version " + versionNumber + ".");
        }
        // The same rule as on the update form, which only accepts future dates
        if (!isFuture(version.getStartDate()) || !isFuture(version.getEndDate())) {
            throw new IllegalArgumentException("Version " + versionNumber
                    + " cannot be restored, because its start or end date has passed. Edit the contract instead.");
        }

        versionRepository.saveIfChanged(contract, "Before a restore", "System");
        contract.setSubject(version.getSubject());
        contract.setDescription(version.getDescription());
        contract.setStartDate(version.getStartDate());
        contract.setEndDate(version.getEndDate());
        contract.setAmount(version.getAmount());
        Customer customer = version.getCustomerId() == null ? null : customerRepository.findByCustomerId(version.getCustomerId());
        if (customer != null) {
            contract.setCustomer(customer);
        }
        contract.setStatus(DRAFT);
        contractRepository.save(contract);

        String user = LoggedInUser.name();
        String note = "Version " + versionNumber + " restored";
        versionRepository.saveIfChanged(contract, note, user);
        if (!DRAFT.equals(oldStatus)) {
            approvalRepository.save(new ContractApproval(contractId, oldStatus, DRAFT, user,
                    note + ", so it needs a new approval", LocalDateTime.now()));
        }
    }

    private ContractVersion require(int contractId, int versionNumber) {
        ContractVersion version = versionRepository.findByContractIdAndVersionNumber(contractId, versionNumber);
        if (version == null) {
            throw new IllegalArgumentException("Version " + versionNumber + " not found.");
        }
        return version;
    }

    private static boolean isFuture(String date) {
        return date != null && LocalDate.parse(date).isAfter(LocalDate.now());
    }

    private static String customer(ContractVersion version) {
        return version.getCustomerId() == null ? "" : text(version.getCustomerName()) + " (#" + version.getCustomerId() + ")";
    }

    private static String amount(BigDecimal amount) {
        return amount == null ? "" : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String text(String s) {
        return s == null ? "" : s;
    }

    /** The description is written in an HTML editor. The page shows it as text, so it cannot run any script. */
    private static String plainText(String html) {
        return HtmlUtils.htmlUnescape(text(html).replaceAll("(?i)<br\\s*/?>|</(p|div|li|h[1-6])>", "\n").replaceAll("<[^>]*>", "")).trim();
    }
}
