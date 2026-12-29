package site.easy.to.build.crm.service.customer;

import org.springframework.web.multipart.MultipartFile;

/** Module 1, UC-4 Import and Export Customers by CSV. */
public interface CustomerCsvService {

    /** Header row of an import file. */
    String IMPORT_HEADER = "name,email,phone,address,city,state,country,position";

    /**
     * Saves every valid row as a customer of the logged-in manager and reports the rejected rows.
     * @throws IllegalArgumentException with a message for the user if the file itself is not accepted
     */
    ImportResult importCsv(MultipartFile file);

    /** All customers as a UTF-8 CSV file. */
    byte[] exportCsv();
}
