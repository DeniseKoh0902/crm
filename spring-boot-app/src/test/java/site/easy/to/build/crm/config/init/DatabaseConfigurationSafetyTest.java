package site.easy.to.build.crm.config.init;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Static checks of the configuration files. No Spring context and no database connection.
 * Maven runs tests with the spring-boot-app directory as the working directory.
 */
class DatabaseConfigurationSafetyTest {

    private static final Path SPRING_SCHEMA = Path.of("src", "main", "resources", "schema.sql");
    private static final Path CANONICAL_SCHEMA = Path.of("..", "database", "schema", "schema.sql");

    @Test
    void springSchemaIsIdenticalToTheCanonicalSharedSchema() throws IOException {
        assertThat(normalised(SPRING_SCHEMA))
                .as("spring-boot-app schema.sql must stay identical to database/schema/schema.sql")
                .isEqualTo(normalised(CANONICAL_SCHEMA));
    }

    @Test
    void schemaNeverSelectsOrCreatesADatabase() throws IOException {
        Pattern forbidden = Pattern.compile("(?im)^\\s*(USE\\s|CREATE\\s+DATABASE|DROP\\s+DATABASE|--\\S*CREATE\\s+DATABASE)");
        assertThat(forbidden.matcher(normalised(SPRING_SCHEMA)).find()).isFalse();
        assertThat(forbidden.matcher(normalised(CANONICAL_SCHEMA)).find()).isFalse();
    }

    @Test
    void defaultConfigurationTargetsDevDatabaseWithRuntimeCredentialsAndNoAutomaticSchemaRun() throws IOException {
        Properties properties = load("application.properties");
        String url = properties.getProperty("spring.datasource.url");

        assertThat(url).contains("crm_springboot_dev");
        assertThatCode(() -> CrmDatabaseSafetyGuard.check(url.replaceAll("^\\$\\{CRM_DB_URL:(.*)}$", "$1")))
                .doesNotThrowAnyException();
        assertThat(properties.getProperty("spring.datasource.username")).isEqualTo("${SQL_NAME}");
        assertThat(properties.getProperty("spring.datasource.password")).isEqualTo("${SQL_PASSWORD}");
        assertThat(properties.getProperty("spring.sql.init.mode")).isEqualTo("${CRM_SQL_INIT_MODE:never}");
    }

    @Test
    void builtConfigurationContainsNoBuildTimeCredentialTokens() throws IOException {
        // Reads the processed copy on the test classpath (target/classes), i.e. after Maven resource filtering.
        String content;
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            assertThat(input).isNotNull();
            content = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertThat(content).doesNotContain("@sql.name@", "@sql.password@");
        String password = System.getenv("SQL_PASSWORD");
        if (password != null && !password.isBlank()) {
            assertThat(content).doesNotContain(password);
        }
        assertThat(content).contains("spring.datasource.password=${SQL_PASSWORD}");
    }

    @Test
    void integrationTestProfileTargetsOnlyTheDisposableTestDatabase() throws IOException {
        Properties properties = load("application-integration-test.properties");
        String url = properties.getProperty("spring.datasource.url");

        assertThat(CrmDatabaseSafetyGuard.databaseNames(url)).containsExactly("crm_springboot_test");
    }

    private static Properties load(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = DatabaseConfigurationSafetyTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertThat(input).as(resource).isNotNull();
            properties.load(input);
        }
        return properties;
    }

    private static String normalised(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
