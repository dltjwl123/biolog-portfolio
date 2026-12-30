package com.biolog.biologserver;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AppleMigrationIntegrationTests {
    @TempDir
    Path legacyMigrations;

    private String databaseUrl() {
        return "jdbc:h2:mem:migration-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
    }

    private Flyway currentMigrations(String url, boolean outOfOrder) {
        return Flyway.configure().dataSource(url, "sa", "")
                .locations("classpath:db/migration/h2").outOfOrder(outOfOrder).load();
    }

    @Test
    void appliedAdministrationMigrationsCanUpgradeToAppleMigrations() {
        String url = databaseUrl();
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/migration/h2")
                .target("10").load().migrate();
        Flyway flyway = currentMigrations(url, false);
        assertEquals(2, flyway.migrate().migrationsExecuted);
        flyway.validate();
        assertEquals("12", flyway.info().current().getVersion().toString());
    }

    @Test
    void legacyAppleHistoryCanBeRenumberedWithoutRecreatingAppleTables() throws Exception {
        String url = databaseUrl();
        Path resources = Path.of("src/main/resources/db/migration/h2");
        try (var files = Files.list(resources)) {
            for (Path file : files.toList()) {
                String name = file.getFileName().toString();
                if (name.matches("V[1-6]__.*")) {
                    Files.copy(file, legacyMigrations.resolve(name));
                } else if (name.startsWith("V11__")) {
                    Files.copy(file, legacyMigrations.resolve(name.replace("V11__", "V7__")));
                } else if (name.startsWith("V12__")) {
                    Files.copy(file, legacyMigrations.resolve(name.replace("V12__", "V8__")));
                }
            }
        }
        Flyway.configure().dataSource(url, "sa", "").locations("filesystem:" + legacyMigrations)
                .load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            assertEquals(1, statement.executeUpdate("UPDATE \"flyway_schema_history\" SET \"version\" = '11', "
                    + "\"script\" = 'V11__allow_apple_registration.sql' WHERE \"version\" = '7' "
                    + "AND \"script\" = 'V7__allow_apple_registration.sql'"));
            assertEquals(1, statement.executeUpdate("UPDATE \"flyway_schema_history\" SET \"version\" = '12', "
                    + "\"script\" = 'V12__store_apple_authorizations.sql' WHERE \"version\" = '8' "
                    + "AND \"script\" = 'V8__store_apple_authorizations.sql'"));
        }
        Flyway flyway = currentMigrations(url, true);
        assertEquals(4, flyway.migrate().migrationsExecuted);
        currentMigrations(url, false).validate();
    }
}
