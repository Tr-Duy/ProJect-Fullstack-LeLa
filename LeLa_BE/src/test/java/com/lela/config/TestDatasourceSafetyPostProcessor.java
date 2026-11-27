package com.lela.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Ngăn test chạy nhầm vào CSDL dev (lela_db) nếu cấu hình datasource không chứa "lela_test".
 */
public class TestDatasourceSafetyPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        validateUrl(environment.getProperty("spring.datasource.url"));
    }

    public static void validateUrl(String url) {
        if (url != null && !url.isBlank() && !url.contains("lela_test")) {
            throw new IllegalStateException(
                    "SAFETY ABORT: Test datasource URL must target 'lela_test' (not dev DB), actual: " + url
            );
        }
    }
}
