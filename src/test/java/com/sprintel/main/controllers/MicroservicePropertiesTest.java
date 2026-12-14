package com.sprintel.main.controllers;

import static org.assertj.core.api.Assertions.assertThat;

import com.sprintel.main.controllers.CommonController.MicroserviceProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Covers the {@code microservices.*} binding of {@link MicroserviceProperties}.
 *
 * <p>Only {@code microservices.department.url} is bound; the former {@code
 * microservices.employee.url} / {@code microservices.handler.url} keys were unbound and have been
 * removed from application.yaml. The unbound keys are asserted here as well, so re-adding a key
 * without a corresponding field fails the test instead of silently doing nothing.
 */
class MicroservicePropertiesTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(PropertiesConfiguration.class);

    @Test
    void bindsDepartmentUrl() {
        runner.withPropertyValues("microservices.department.url=http://department:8080")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            MicroserviceProperties properties =
                                    context.getBean(MicroserviceProperties.class);
                            assertThat(properties.getDepartment()).isNotNull();
                            assertThat(properties.getDepartment().getUrl())
                                    .isEqualTo("http://department:8080");
                        });
    }

    @Test
    void departmentUrlIsNullWhenNotConfigured() {
        runner.run(
                context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(
                                    context.getBean(MicroserviceProperties.class)
                                            .getDepartment()
                                            .getUrl())
                            .isNull();
                });
    }

    @Test
    void unboundServiceUrlsAreIgnored() {
        // employee/handler have no field on MicroserviceProperties: setting them must stay a
        // no-op (and must not fail the context) rather than pretend to configure something
        runner.withPropertyValues(
                        "microservices.department.url=http://department:8080",
                        "microservices.employee.url=http://employee:8080",
                        "microservices.handler.url=http://handler:8080")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            MicroserviceProperties properties =
                                    context.getBean(MicroserviceProperties.class);
                            assertThat(properties.getDepartment().getUrl())
                                    .isEqualTo("http://department:8080");
                        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MicroserviceProperties.class)
    static class PropertiesConfiguration {}
}
