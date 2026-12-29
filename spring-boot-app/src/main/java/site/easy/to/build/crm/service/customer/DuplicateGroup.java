package site.easy.to.build.crm.service.customer;

import site.easy.to.build.crm.entity.Customer;

import java.util.List;

/** Customers that may be the same person (UC-2), each with the reasons why it matches others in the group. */
public record DuplicateGroup(List<Member> members) {

    public record Member(Customer customer, List<String> reasons) {
    }

    public boolean contains(int customerId) {
        return members.stream().anyMatch(m -> m.customer().getCustomerId() == customerId);
    }
}
