package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class IsolatedTestDatasourceTest {
    @Test
    void acceptsMatchingLocalTestEndpointsOnCiAndDeveloperPorts() {
        for (String port : new String[] {"3306", "23307"}) {
            String url = "jdbc:mysql://127.0.0.1:" + port + "/edumate_test";
            assertThatCode(() -> IsolatedTestDatasource.verify(url + "?useSSL=false", url, url,
                    "edumate_test")).doesNotThrowAnyException();
        }
    }

    @Test
    void rejectsUnsafeOrMismatchedConfigurationAndActualConnection() {
        String safe = "jdbc:mysql://127.0.0.1:3306/edumate_test";
        for (String unsafe : new String[] {"jdbc:mysql://remote:3306/edumate_test",
                "jdbc:mysql://127.0.0.1:3306/production", "jdbc:mysql://127.0.0.1:23307/edumate_test",
                "jdbc:mysql://127.0.0.1:3306/app_test"}) {
            assertThatThrownBy(() -> IsolatedTestDatasource.verify(unsafe, safe, safe, "edumate_test"))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> IsolatedTestDatasource.verify(safe, unsafe, safe, "edumate_test"))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> IsolatedTestDatasource.verify(safe, safe, unsafe, "edumate_test"))
                    .isInstanceOf(IllegalStateException.class);
        }
        assertThatThrownBy(() -> IsolatedTestDatasource.verify(safe, safe, safe, "app_test"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsAlternateDatasourceBeforeContextStartup() {
        for (String property : new String[] {"spring.flyway.url", "spring.flyway.schemas",
                "spring.flyway.default-schema", "spring.flyway.init-sqls", "spring.datasource.hikari.jdbc-url",
                "spring.datasource.hikari.connection-init-sql", "spring.datasource.hikari.data-source-class-name",
                "spring.datasource.hikari.catalog", "spring.datasource.hikari.schema",
                "spring.datasource.jndi-name", "spring.datasource.hikari.data-source-properties.databaseName"}) {
            var env = new MockEnvironment().withProperty(property, "unsafe");
            try (var context = mock(ConfigurableApplicationContext.class)) {
                when(context.getEnvironment()).thenReturn(env);
                assertThatThrownBy(() -> new CourseTestDatasourceInitializer().initialize(context))
                        .isInstanceOf(IllegalStateException.class).hasMessageContaining("Refusing course test startup");
            }
        }
    }
}
