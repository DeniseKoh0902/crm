package site.easy.to.build.crm.service.contract;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.repository.LeadRepository;

import java.util.Objects;

import java.util.List;

@Service
public class ContractServiceImpl implements ContractService {

    private final ContractRepository contractRepository;
    private final LeadRepository leadRepository;

    public ContractServiceImpl(ContractRepository contractRepository, LeadRepository leadRepository) {
        this.contractRepository = contractRepository;
        this.leadRepository = leadRepository;
    }

    @Override
    public Contract findByContractId(int id) {
        return contractRepository.findByContractId(id);
    }

    @Override
    public Contract findByLeadId(int leadId) {
        return contractRepository.findByLead_LeadId(leadId).orElse(null);
    }

    @Override
    public boolean hasContractForLead(int leadId) {
        return contractRepository.existsByLead_LeadId(leadId);
    }

    @Override
    @Transactional(readOnly = true)
    public Lead findWonLeadForConversion(int leadId, int userId, boolean manager) {
        Lead lead = leadRepository.findByLeadId(leadId);
        validateConversionLead(lead, userId, manager);
        if (lead.getPipelineStage() != PipelineStage.WON) {
            throw new IllegalArgumentException("Only a WON lead can be converted into a contract");
        }
        return lead;
    }

    @Override
    @Transactional
    public Contract convertWonLead(Contract contract, int leadId, User creator, boolean manager) {
        if (creator == null) {
            throw new IllegalArgumentException("A contract creator is required");
        }
        Lead lead = leadRepository.findByLeadIdForUpdate(leadId);
        validateConversionLead(lead, creator.getId(), manager);

        Contract existing = contractRepository.findByLead_LeadId(leadId).orElse(null);
        if (existing != null) {
            return existing;
        }
        if (lead.getPipelineStage() != PipelineStage.WON) {
            throw new IllegalArgumentException("Only a WON lead can be converted into a contract");
        }
        if (lead.getCustomer() == null) {
            throw new IllegalArgumentException("The lead must have an associated customer before conversion");
        }

        contract.setLead(lead);
        contract.setCustomer(lead.getCustomer());
        contract.setUser(creator);
        return contractRepository.save(contract);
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
    public Contract save(Contract contract) {
        contractRepository.save(contract);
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
    public List<Contract> getRecentCustomerContracts(int customerId, int limit) {
        Pageable pageable = PageRequest.of(0,limit);
        return contractRepository.findByCustomerCustomerIdOrderByCreatedAtDesc(customerId, pageable);
    }

    @Override
    public long countByCustomerId(int customerId) {
        return contractRepository.countByCustomerCustomerId(customerId);
    }

    @Override
    public long countByUserId(int userId) {
        return contractRepository.countByUserId(userId);
    }

    @Override
    public void deleteAllByCustomer(Customer customer) {
        contractRepository.deleteAllByCustomer(customer);
    }

    private void validateConversionLead(Lead lead, int userId, boolean manager) {
        if (lead == null) {
            throw new IllegalArgumentException("Lead not found");
        }
        if (!manager && (lead.getEmployee() == null
                || !Objects.equals(lead.getEmployee().getId(), userId))) {
            throw new AccessDeniedException("You are not authorized to convert this lead");
        }
    }
}
