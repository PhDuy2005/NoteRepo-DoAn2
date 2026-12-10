package com.uit.se.doan2.edumate.security;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.user.service.AdminBootstrapService;

@Component
@Profile("admin-bootstrap")
public class BootstrapRunner implements ApplicationRunner {
    private final AdminBootstrapService bootstrapService;
    private final Environment environment;
    private final ConfigurableApplicationContext context;

    public BootstrapRunner(AdminBootstrapService bootstrapService, Environment environment,
            ConfigurableApplicationContext context) {
        this.bootstrapService = bootstrapService;
        this.environment = environment;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        bootstrapService.bootstrap(environment.getRequiredProperty("BOOTSTRAP_ADMIN_USERNAME"),
                environment.getRequiredProperty("BOOTSTRAP_ADMIN_PASSWORD"));
        context.close();
    }
}
