package site.easy.to.build.crm.service.contract;

import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;

import java.util.List;

public interface ContractService {
    public Contract findByContractId(int id);

    public List<Contract> findAll();

    public List<Contract> getCustomerContracts(int customerId);

    public List<Contract> getEmployeeCreatedContracts(int userId);

    /** Also saves a version (UC-18). To save an edit, use ContractApprovalService.saveEdited. */
    public Contract save(Contract contract);

    public void delete(Contract contract);

    public List<Contract> getRecentContracts(int userId, int limit);

    /** Active and expired contracts of a customer. Customers never see the other statuses. */
    List<Contract> getContractsVisibleToCustomer(int customerId);

    boolean isVisibleToCustomer(Contract contract);

    /** For the customer dashboard: only contracts that the customer may see. */
    public List<Contract> getRecentCustomerContracts(int customerId, int limit);

    /** For the customer dashboard: only contracts that the customer may see. */
    public long countByCustomerId(int customerId);

    public long countByUserId(int userId);

    public void deleteAllByCustomer(Customer customer);

    /** Gives every contract of one customer to another customer and returns how many were moved (UC-3 merge). */
    int moveToCustomer(Customer from, Customer to);

    /** The contract linked to this lead, or null if there is none. */
    public Contract findByLeadId(int leadId);
}
