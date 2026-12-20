package site.easy.to.build.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in integration test (formerly CrmApplicationTests). It starts the full application
 * against the disposable MySQL database crm_springboot_test and therefore runs only with
 * {@code mvn verify -Pintegration}. Ordinary {@code mvn test} does not run *IT classes.
 */
@SpringBootTest
@ActiveProfiles("integration-test")
class CrmApplicationIT {

	@Autowired
	private DataSource dataSource;

	@Test
	void contextLoadsAgainstTheDisposableTestDatabaseOnly() throws Exception {
		try (Connection connection = dataSource.getConnection()) {
			assertThat(connection.getCatalog()).isEqualTo("crm_springboot_test");
		}
	}

}
