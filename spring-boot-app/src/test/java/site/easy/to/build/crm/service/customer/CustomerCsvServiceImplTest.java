package site.easy.to.build.crm.service.customer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unit tests for Module 1, UC-4 Import and Export Customers by CSV (no database needed). */
class CustomerCsvServiceImplTest {

    private static final String HEADER = CustomerCsvService.IMPORT_HEADER + "\n";

    private final CustomerService customerService = mock(CustomerService.class);
    private final CustomerLoginInfoService loginService = mock(CustomerLoginInfoService.class);
    private final AuditLogService auditLogService = mock(AuditLogService.class);
    private final User manager = new User();
    private CustomerCsvServiceImpl service;

    @BeforeEach
    void setUp() {
        UserService userService = mock(UserService.class);
        AuthenticationUtils authenticationUtils = mock(AuthenticationUtils.class);
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(3);
        when(userService.findById(3)).thenReturn(manager);
        when(loginService.save(any())).thenAnswer(call -> call.getArgument(0));
        when(customerService.save(any())).thenAnswer(call -> call.getArgument(0));
        service = new CustomerCsvServiceImpl(customerService, loginService, userService, authenticationUtils, auditLogService);
    }

    @Test
    void validRowIsSavedForTheManagerWithALogin() {
        ImportResult result = service.importCsv(csv("\uFEFF" + HEADER
                + "Ali,ali@x.com,'+60 12-345,\"12, Jalan \"\"A\"\"\",KL,WP,Malaysia,Manager\r\n"));

        assertThat(result).isEqualTo(new ImportResult(1, 1, List.of()));
        ArgumentCaptor<Customer> saved = ArgumentCaptor.forClass(Customer.class);
        verify(customerService).save(saved.capture());
        Customer c = saved.getValue();
        assertThat(c.getAddress()).isEqualTo("12, Jalan \"A\"");
        assertThat(c.getPhone()).isEqualTo("+60 12-345");
        assertThat(c.getUser()).isSameAs(manager);
        assertThat(c.getCreatedAt()).isNotNull();
        assertThat(c.getCustomerLoginInfo().getEmail()).isEqualTo("ali@x.com");
        assertThat(c.getCustomerLoginInfo().isPasswordSet()).isFalse();
    }

    @Test
    void eachInvalidRowIsRejectedWithItsReason() {
        Customer existing = new Customer();
        existing.setEmail("Used@x.com");
        when(customerService.findAll()).thenReturn(List.of(existing));

        ImportResult result = service.importCsv(csv(HEADER
                + "Good,good@x.com,,,,,Malaysia,\n"          // row 2
                + ",noname@x.com,,,,,Malaysia,\n"            // row 3
                + "A,,,,,,Malaysia,\n"                       // row 4
                + "A,not-an-email,,,,,Malaysia,\n"           // row 5
                + "A,used@x.com,,,,,Malaysia,\n"             // row 6
                + "A,GOOD@x.com,,,,,Malaysia,\n"             // row 7
                + ",,,,,,,\n"                                // row 8, blank: skipped
                + "A,a@x.com,,,,,,\n"                        // row 9
                + "A,b@x.com,01x,,,,Malaysia,\n"             // row 10
                + "A,c@x.com,123456789012345678901,,,,Malaysia,\n" // row 11
                + "A,d@x.com,,12, Jalan A,,,Malaysia,\n"     // row 12
                + "x".repeat(256) + ",e@x.com,,,,,Malaysia,\n")); // row 13

        assertThat(result.totalRows()).isEqualTo(11);
        assertThat(result.importedRows()).isEqualTo(1);
        assertThat(result.rejectedRows()).extracting(r -> r.rowNumber() + " " + r.reason()).containsExactly(
                "3 name is required",
                "4 email is required",
                "5 invalid email format",
                "6 email is already used by an existing customer",
                "7 email is repeated in this file",
                "9 country is required",
                "10 phone can only have digits, spaces, + and -, at most 20 characters",
                "11 phone can only have digits, spaces, + and -, at most 20 characters",
                "12 expected 8 columns but found 9",
                "13 name is longer than 255 characters");
        verify(auditLogService).record((Authentication) any(), eq("IMPORT_CSV"), any(),
                eq("Imported 1 customer from customers.csv (10 rejected)"));
    }

    @Test
    void wrongFilesAreRejected() {
        byte[] ok = HEADER.getBytes(StandardCharsets.UTF_8);
        assertRejected(new MockMultipartFile("file", "customers.xlsx", null, ok), CustomerCsvServiceImpl.BAD_FILE);
        assertRejected(new MockMultipartFile("file", "customers.csv", null, new byte[0]), CustomerCsvServiceImpl.BAD_FILE);
        assertRejected(new MockMultipartFile("file", "customers.csv", null, new byte[2 * 1024 * 1024 + 1]), CustomerCsvServiceImpl.BAD_FILE);
        assertRejected(csv("name,email\nA,a@x.com\n"), CustomerCsvServiceImpl.BAD_FILE);
        assertRejected(csv(HEADER + "\"A,a@x.com"), CustomerCsvServiceImpl.OPEN_QUOTE);
        assertRejected(new MockMultipartFile("file", "customers.csv", null, new byte[]{(byte) 0xE9, ','}), CustomerCsvServiceImpl.NOT_UTF8);
        verify(customerService, never()).save(any());
    }

    @Test
    void exportQuotesValuesAndDisablesFormulas() {
        Customer c = new Customer();
        c.setCustomerId(4);
        c.setName("=1+1");
        c.setEmail("a@x.com");
        c.setPhone("+6012");
        c.setAddress("12, Jalan \"A\"");
        c.setCreatedAt(LocalDateTime.of(2026, 12, 27, 9, 5));
        when(customerService.findAll()).thenReturn(List.of(c));

        assertThat(new String(service.exportCsv(), StandardCharsets.UTF_8)).isEqualTo(
                "\uFEFFcustomer ID,name,email,phone,address,city,state,country,position,date created\r\n"
                        + "4,'=1+1,a@x.com,'+6012,\"12, Jalan \"\"A\"\"\",,,,,2026-12-27 09:05:00\r\n");
    }

    @Test
    void exportWithoutCustomersHasOnlyTheHeader() {
        assertThat(new String(service.exportCsv(), StandardCharsets.UTF_8).split("\r\n")).hasSize(1);
    }

    private void assertRejected(MockMultipartFile file, String message) {
        assertThatThrownBy(() -> service.importCsv(file)).isInstanceOf(IllegalArgumentException.class).hasMessage(message);
    }

    private static MockMultipartFile csv(String text) {
        return new MockMultipartFile("file", "customers.csv", "text/csv", text.getBytes(StandardCharsets.UTF_8));
    }
}
