package com.lela.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TestDatasourceSafetyGuardTest {

    @Test
    void rejectsDevDatabaseUrlAndAllowsTestDatabaseUrl() {
        assertThrows(IllegalStateException.class,
                () -> TestDatasourceSafetyPostProcessor.validateUrl("jdbc:mysql://localhost:3306/lela_db"));
        assertDoesNotThrow(
                () -> TestDatasourceSafetyPostProcessor.validateUrl("jdbc:mysql://localhost:3306/lela_test"));
    }
}
