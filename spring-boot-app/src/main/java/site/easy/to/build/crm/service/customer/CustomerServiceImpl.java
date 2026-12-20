package site.easy.to.build.crm.service.customer;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.service.lead.scoring.LeadScoringService;
import site.easy.to.build.crm.repository.CustomerRepository;
import site.easy.to.build.crm.entity.Customer;

import java.util.List;
import java.util.Objects;

@Service
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customerRepository;
    private final LeadScoringService leadScoringService;

    public CustomerServiceImpl(CustomerRepository customerRepository, LeadScoringService leadScoringService) {
        this.customerRepository = customerRepository;
        this.leadScoringService = leadScoringService;
    }

    @Override
    public Customer findByCustomerId(int customerId) {
        return customerRepository.findByCustomerId(customerId);
    }

    @Override
    public Customer findByEmail(String email) {
        return customerRepository.findByEmail(email);
    }

    @Override
    public List<Customer> findByUserId(int userId) {
        return customerRepository.findByUserId(userId);
    }

    @Override
    public List<Customer> findAll() {
        return customerRepository.findAll();
    }

    @Override
    @Transactional
    public Customer save(Customer customer) {
        Customer previous = customer.getCustomerId() == null
                ? null
                : customerRepository.findByCustomerId(customer.getCustomerId());
        Customer savedCustomer = customerRepository.save(customer);
        if (previous != null
                && (!Objects.equals(previous.getPhone(), savedCustomer.getPhone())
                || !Objects.equals(previous.getEmail(), savedCustomer.getEmail()))) {
            leadScoringService.recalculateForCustomer(savedCustomer.getCustomerId());
        }
        return savedCustomer;
    }

    @Override
    public void delete(Customer customer) {
        customerRepository.delete(customer);
    }

    @Override
    public List<Customer> getRecentCustomers(int userId, int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return customerRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Override
    public long countByUserId(int userId) {
        return customerRepository.countByUserId(userId);
    }
}
