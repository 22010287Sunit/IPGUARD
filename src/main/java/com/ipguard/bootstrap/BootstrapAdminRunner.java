package com.ipguard.bootstrap;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class BootstrapAdminRunner implements ApplicationRunner {

    private final Environment environment;
    private final BootstrapAdminService bootstrapAdminService;

    public BootstrapAdminRunner(Environment environment, BootstrapAdminService bootstrapAdminService) {
        this.environment = environment;
        this.bootstrapAdminService = bootstrapAdminService;
    }

    @Override
    public void run(ApplicationArguments args) {
        bootstrapAdminService.bootstrap(
                environment.getProperty("BOOTSTRAP_ADMIN_EMAIL"),
                environment.getProperty("BOOTSTRAP_ADMIN_DISPLAY_NAME"),
                environment.getProperty("BOOTSTRAP_ADMIN_PASSWORD"));
    }
}
