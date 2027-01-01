package site.easy.to.build.crm.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/** A copy of a contract's content after one change (Module 4, UC-18 Manage Contract Versions). Read-only once saved. */
@Entity
@Table(name = "contract_version")
public class ContractVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "contract_id", nullable = false)
    private int contractId;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "subject")
    private String subject;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "start_date")
    private String startDate;

    @Column(name = "end_date")
    private String endDate;

    @Column(name = "amount", precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "customer_id")
    private Integer customerId;

    @Column(name = "customer_name")
    private String customerName;    // kept, so an old version can still be read after the customer is deleted

    @Column(name = "note")
    private String note;

    @Column(name = "created_by", nullable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public ContractVersion() {
    }

    public ContractVersion(Contract contract, int versionNumber, String note, String createdBy, LocalDateTime createdAt) {
        this.contractId = contract.getContractId();
        this.versionNumber = versionNumber;
        this.subject = contract.getSubject();
        this.description = contract.getDescription();
        this.startDate = contract.getStartDate();
        this.endDate = contract.getEndDate();
        this.amount = contract.getAmount();
        this.customerId = contract.getCustomer() == null ? null : contract.getCustomer().getCustomerId();
        this.customerName = contract.getCustomer() == null ? null : contract.getCustomer().getName();
        this.note = note;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    /** True if the contract still has the content of this version. */
    public boolean hasContentOf(Contract contract) {
        Integer currentCustomer = contract.getCustomer() == null ? null : contract.getCustomer().getCustomerId();
        return Objects.equals(subject, contract.getSubject())
                && Objects.equals(emptyToNull(description), emptyToNull(contract.getDescription()))
                && Objects.equals(startDate, contract.getStartDate())
                && Objects.equals(endDate, contract.getEndDate())
                && (amount == null ? contract.getAmount() == null
                        : contract.getAmount() != null && amount.compareTo(contract.getAmount()) == 0)
                && Objects.equals(customerId, currentCustomer);
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    public Long getId() { return id; }
    public int getContractId() { return contractId; }
    public int getVersionNumber() { return versionNumber; }
    public String getSubject() { return subject; }
    public String getDescription() { return description; }
    public String getStartDate() { return startDate; }
    public String getEndDate() { return endDate; }
    public BigDecimal getAmount() { return amount; }
    public Integer getCustomerId() { return customerId; }
    public String getCustomerName() { return customerName; }
    public String getNote() { return note; }
    public String getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
