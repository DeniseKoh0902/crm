package site.easy.to.build.crm.config.init;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit tests only: no Spring context and no database connection. */
class CrmDatabaseSafetyGuardTest {

    private final CrmDatabaseSafetyGuard guard = new CrmDatabaseSafetyGuard();

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:mysql://localhost:3306/crm",
            "jdbc:mysql://localhost:3306/crm?createDatabaseIfNotExist=true",
            "jdbc:mysql://localhost/CRM",
            "jdbc:mysql://127.0.0.1:3306/ crm ",
            "jdbc:mysql://db.example:3306/crm;foo=bar",
            "jdbc:mysql://localhost:3306/?databaseName=crm",
            "jdbc:mysql://localhost:3306/crm_springboot_dev?databaseName=crm"
    })
    void refusesTheProtectedCrmDatabase(String url) {
        assertThatThrownBy(() -> CrmDatabaseSafetyGuard.check(url))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("protected database");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:mysql://localhost:3306/crm_springboot_dev",
            "jdbc:mysql://localhost:3306/crm_springboot_test?useSSL=false",
            "jdbc:mysql://localhost:3306/crm_osgi_dev",
            "jdbc:mysql://localhost:3306/crmx",
            "jdbc:mysql://localhost:3306/my_crm"
    })
    void allowsTheSeparateProjectDatabases(String url) {
        assertThatCode(() -> CrmDatabaseSafetyGuard.check(url)).doesNotThrowAnyException();
    }

    @Test
    void ignoresMissingUrl() {
        assertThatCode(() -> CrmDatabaseSafetyGuard.check(null)).doesNotThrowAnyException();
        assertThatCode(() -> CrmDatabaseSafetyGuard.check(" ")).doesNotThrowAnyException();
    }

    @Test
    void extractsDatabaseNameFromUrlPath() {
        assertThat(CrmDatabaseSafetyGuard.databaseNames("jdbc:mysql://localhost:3306/crm_springboot_dev?x=1"))
                .containsExactly("crm_springboot_dev");
    }

    @Test
    void environmentPointingAtCrmStopsStartupBeforeAnyBeanIsCreated() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/crm");
        assertThatThrownBy(() -> guard.postProcessEnvironment(environment, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void environmentOverrideThroughCrmDbUrlIsAlsoChecked() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("CRM_DB_URL", "jdbc:mysql://localhost:3306/crm")
                .withProperty("spring.datasource.url",
                        "${CRM_DB_URL:jdbc:mysql://localhost:3306/crm_springboot_dev}");
        assertThatThrownBy(() -> guard.postProcessEnvironment(environment, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class);
    }
}
