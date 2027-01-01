package site.easy.to.build.crm.service.contract;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.repository.ContractVersionRepository;

import java.util.List;

@Service
public class ContractServiceImpl implements ContractService {

    /** Customers never see contracts that are not approved, or that are canceled or archived. */
    private static final List<String> VISIBLE_TO_CUSTOMER = List.of("active", "expired");

    private final ContractRepository contractRepository;
    private final ContractVersionRepository versionRepository;

    public ContractServiceImpl(ContractRepository contractRepository, ContractVersionRepository versionRepository) {
        this.contractRepository = contractRepository;
        this.versionRepository = versionRepository;
    }

    @Override
    public Contract findByContractId(int id) {
        return contractRepository.findByContractId(id);
    }

    @Override
    public List<Contract> findAll() {
        return contractRepository.findAll();
    }

    @Override
    public List<Contract> getCustomerContracts(int customerId) {
        return contractRepository.findByCustomerCustomerId(customerId);
    }

    @Override
    public List<Contract> getEmployeeCreatedContracts(int userId) {
        return contractRepository.findByUserId(userId);
    }

    @Override
    @Transactional
    public Contract save(Contract contract) {
        boolean isNew = contract.getContractId() == 0;
        contractRepository.save(contract);
        versionRepository.saveIfChanged(contract, isNew ? "Created" : "Edited", LoggedInUser.name());
        return contract;
    }

    @Override
    public void delete(Contract contract) {
        contractRepository.delete(contract);
    }

    @Override
    public List<Contract> getRecentContracts(int userId, int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return contractRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Override
    public List<Contract> getContractsVisibleToCustomer(int customerId) {
        return contractRepository.findByCustomerCustomerIdAndStatusIn(customerId, VISIBLE_TO_CUSTOMER);
    }

    @Override
    public boolean isVisibleToCustomer(Contract contract) {
        return contract.getStatus() != null && VISIBLE_TO_CUSTOMER.contains(contract.getStatus());
    }

    @Override
    public List<Contract> getRecentCustomerContracts(int customerId, int limit) {
        Pageable pageable = PageRequest.of(0,limit);
        return contractRepository.findByCustomerCustomerIdAndStatusInOrderByCreatedAtDesc(customerId, VISIBLE_TO_CUSTOMER, pageable);
    }

    @Override
    public long countByCustomerId(int customerId) {
        return contractRepository.countByCustomerCustomerIdAndStatusIn(customerId, VISIBLE_TO_CUSTOMER);
    }

    @Override
    public long countByUserId(int userId) {
        return contractRepository.countByUserId(userId);
    }

    @Override
    public void deleteAllByCustomer(Customer customer) {
        contractRepository.deleteAllByCustomer(customer);
    }

    @Override
    @Transactional
    public int moveToCustomer(Customer from, Customer to) {
        return contractRepository.moveToCustomer(from, to);
    }

    @Override
    public Contract findByLeadId(int leadId) {
        return contractRepository.findByLeadId(leadId);
    }
}
