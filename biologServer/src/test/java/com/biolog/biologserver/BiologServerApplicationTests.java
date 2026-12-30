package com.biolog.biologserver;

import com.biolog.biologserver.logging.ApiRequestLoggingFilter;
import com.biolog.biologserver.admin.config.AdminSecurityFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletContextInitializerBeans;
import org.springframework.context.ConfigurableApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class BiologServerApplicationTests {
    @Autowired
    private ConfigurableApplicationContext applicationContext;

    @Test
    void registersRequestLoggingBeforeAdministratorAuthentication() {
        ServletContextInitializerBeans initializers = new ServletContextInitializerBeans(applicationContext);
        FilterRegistrationBean<?> loggingRegistration = initializers.stream()
                .filter(initializer -> initializer instanceof FilterRegistrationBean<?> registration
                        && registration.getFilter() instanceof ApiRequestLoggingFilter)
                .map(initializer -> (FilterRegistrationBean<?>) initializer)
                .findFirst().orElseThrow();
        FilterRegistrationBean<?> authenticationRegistration = initializers.stream()
                .filter(initializer -> initializer instanceof FilterRegistrationBean<?> registration
                        && registration.getFilter() instanceof AdminSecurityFilter)
                .map(initializer -> (FilterRegistrationBean<?>) initializer)
                .findFirst().orElseThrow();

        assertThat(loggingRegistration.isEnabled()).isTrue();
        assertThat(authenticationRegistration.isEnabled()).isTrue();
        assertThat(loggingRegistration.getOrder()).isLessThan(authenticationRegistration.getOrder());
        assertThat(initializers.stream().toList().indexOf(loggingRegistration))
                .isLessThan(initializers.stream().toList().indexOf(authenticationRegistration));
    }

}
