package com.playspace.api.config;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Adapta apenas nomes de constraints gerados pelo Hibernate antes da adoção do
 * Flyway. A normalização acontece antes da V6 sem alterar o checksum de uma
 * migration já publicada.
 */
@Component
public class LegacyConstraintNameCallback implements Callback {
    private static final Logger log = LoggerFactory.getLogger(LegacyConstraintNameCallback.class);
    private static final List<ConstraintName> LEGACY_NAMES = List.of(
            new ConstraintName("users", "users_favorite_modality_check", "ck_users_favorite_modality"),
            new ConstraintName("court", "court_modality_check", "ck_court_modality"),
            new ConstraintName("reservation", "reservation_modality_check", "ck_reservation_modality"),
            new ConstraintName("partner_ad", "partner_ad_modality_check", "ck_partner_ad_modality"),
            new ConstraintName("championship", "championship_modality_check", "ck_championship_modality")
    );

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.BEFORE_MIGRATE;
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return true;
    }

    @Override
    public void handle(Event event, Context context) {
        try {
            normalize(context.getConnection(), schema(context));
        } catch (SQLException exception) {
            throw new FlywayException("Não foi possível normalizar as constraints do schema legado.", exception);
        }
    }

    @Override
    public String getCallbackName() {
        return "PlaySpace legacy constraint normalization";
    }

    private void normalize(Connection connection, String schema) throws SQLException {
        for (var constraint : LEGACY_NAMES) {
            if (exists(connection, schema, constraint.table(), constraint.legacyName())
                    && !exists(connection, schema, constraint.table(), constraint.flywayName())) {
                try (var statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE " + constraint.table()
                            + " RENAME CONSTRAINT " + constraint.legacyName()
                            + " TO " + constraint.flywayName());
                }
                log.info(
                        "Constraint legado normalizado: table={}, from={}, to={}",
                        constraint.table(), constraint.legacyName(), constraint.flywayName()
                );
            }
        }
    }

    private boolean exists(Connection connection, String schema, String table, String name) throws SQLException {
        try (var statement = connection.prepareStatement("""
                select count(*)
                  from information_schema.table_constraints
                 where lower(table_schema) = lower(?)
                   and lower(table_name) = lower(?)
                   and lower(constraint_name) = lower(?)
                """)) {
            statement.setString(1, schema);
            statement.setString(2, table);
            statement.setString(3, name);
            try (var result = statement.executeQuery()) {
                return result.next() && result.getLong(1) > 0;
            }
        }
    }

    private String schema(Context context) throws SQLException {
        var configured = context.getConfiguration().getDefaultSchema();
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        var current = context.getConnection().getSchema();
        return current == null || current.isBlank() ? "public" : current;
    }

    private record ConstraintName(String table, String legacyName, String flywayName) {
    }
}
