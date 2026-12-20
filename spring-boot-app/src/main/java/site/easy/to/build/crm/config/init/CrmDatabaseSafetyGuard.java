package site.easy.to.build.crm.config.init;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Refuses to start the application when the configured datasource points at a protected
 * database (the original shared development database named {@code crm}).
 *
 * <p>Runs as an {@link EnvironmentPostProcessor}, after all configuration has been loaded
 * but before any bean (DataSource, schema initialisation, JPA) is created, so no SQL can
 * reach the protected database. Registered in {@code META-INF/spring.factories}.
 */
public class CrmDatabaseSafetyGuard implements EnvironmentPostProcessor, Ordered {

    static final String DATASOURCE_URL_PROPERTY = "spring.datasource.url";
    static final Set<String> PROTECTED_DATABASE_NAMES = Set.of("crm");

    // jdbc:<subprotocol>://<hosts>/<database>[?params] - database is the first path segment.
    private static final Pattern PATH_DATABASE = Pattern.compile("^jdbc:[^/]*//[^/]*/([^/?;]*)");
    private static final Pattern DATABASE_NAME_PARAMETER =
            Pattern.compile("[?&;]databaseName=([^&;]*)", Pattern.CASE_INSENSITIVE);

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        check(environment.getProperty(DATASOURCE_URL_PROPERTY));
    }

    static void check(String jdbcUrl) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) {
            return;
        }
        for (String databaseName : databaseNames(jdbcUrl)) {
            if (PROTECTED_DATABASE_NAMES.contains(databaseName.trim().toLowerCase(Locale.ROOT))) {
                throw new IllegalStateException("Refusing to start: the datasource URL targets the protected database '"
                        + databaseName + "'. Use crm_springboot_dev (default) or crm_springboot_test. "
                        + "See database/README.md.");
            }
        }
    }

    static Set<String> databaseNames(String jdbcUrl) {
        Set<String> names = new LinkedHashSet<>();
        Matcher path = PATH_DATABASE.matcher(jdbcUrl.trim());
        if (path.find()) {
            names.add(path.group(1));
        }
        Matcher parameter = DATABASE_NAME_PARAMETER.matcher(jdbcUrl);
        while (parameter.find()) {
            names.add(parameter.group(1));
        }
        return names;
    }

    @Override
    public int getOrder() {
        // After Spring Boot has loaded application.properties, profiles and environment variables.
        return Ordered.LOWEST_PRECEDENCE;
    }
}
