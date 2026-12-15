package com.uit.se.doan2.edumate;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

/** Checks the datasource before Spring creates Flyway, JPA, or bootstrap fixtures. */
public class CourseTestDatasourceInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        var env = context.getEnvironment();
        rejectAlternateDatasourceConfiguration(env);
        String declared = System.getenv("DB_URL");
        String configured = env.getProperty("spring.datasource.url");
        IsolatedTestDatasource.verifyConfigured(declared, configured);
        try (var connection = DriverManager.getConnection(configured,
                env.getProperty("spring.datasource.username"), env.getProperty("spring.datasource.password"))) {
            IsolatedTestDatasource.verify(declared, configured, connection.getMetaData().getURL(),
                    connection.getCatalog());
        } catch (SQLException exception) {
            throw new IllegalStateException("Refusing course test startup: cannot verify test datasource", exception);
        }
    }

    static void rejectAlternateDatasourceConfiguration(Environment env) {
        String[] alternateProperties = {"spring.flyway.url", "spring.flyway.schemas",
            "spring.flyway.default-schema", "spring.flyway.init-sqls", "spring.datasource.hikari.jdbc-url",
            "spring.datasource.hikari.connection-init-sql", "spring.datasource.hikari.data-source-class-name",
            "spring.datasource.hikari.catalog", "spring.datasource.hikari.schema",
            "spring.datasource.jndi-name"};
        for (String property : alternateProperties) {
            if (env.getProperty(property) != null && !env.getProperty(property).isBlank()) {
                throw new IllegalStateException("Refusing course test startup: alternate datasource configuration "
                        + property);
            }
        }
        Map<String, String> properties = Binder.get(env).bind("spring.datasource.hikari.data-source-properties",
                Bindable.mapOf(String.class, String.class)).orElse(Map.of());
        if (!properties.isEmpty()) {
            throw new IllegalStateException("Refusing course test startup: alternate Hikari datasource properties");
        }
    }
}
