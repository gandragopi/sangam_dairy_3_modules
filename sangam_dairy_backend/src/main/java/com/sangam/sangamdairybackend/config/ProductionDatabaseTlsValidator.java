package com.sangam.sangamdairybackend.config;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class ProductionDatabaseTlsValidator {

    private static final String JDBC_PREFIX =
            "jdbc:postgresql://";

    private static final Set<String> ALLOWED_PARAMETERS =
            Set.of(
                    "sslmode",
                    "gssencmode",
                    "ssl",
                    "sslrootcert",
                    "connectTimeout",
                    "socketTimeout",
                    "ApplicationName"
            );

    private ProductionDatabaseTlsValidator() {
    }

    public static void validate(String jdbcUrl) {

        if (jdbcUrl == null
                || jdbcUrl.isBlank()
                || !jdbcUrl.startsWith(JDBC_PREFIX)
                || jdbcUrl.codePoints().anyMatch(
                        Character::isISOControl
                )
                || jdbcUrl.contains("#")) {

            throw invalidConfiguration();
        }

        int queryIndex = jdbcUrl.indexOf('?');

        if (queryIndex < 0
                || queryIndex == jdbcUrl.length() - 1) {

            throw invalidConfiguration();
        }

        String target = jdbcUrl.substring(
                JDBC_PREFIX.length(),
                queryIndex
        );

        validateTarget(target);

        String query = jdbcUrl.substring(queryIndex + 1);

        Map<String, String> parameters =
                parseParameters(query);

        // Require certificate and hostname verification.
        if (!"verify-full".equals(
                parameters.get("sslmode"))) {

            throw new IllegalStateException(
                    "Production PostgreSQL requires "
                            + "sslmode=verify-full"
            );
        }

        // Require TLS instead of GSS encryption negotiation.
        if (!"disable".equals(
                parameters.get("gssencmode"))) {

            throw new IllegalStateException(
                    "Production PostgreSQL requires "
                            + "gssencmode=disable"
            );
        }

        if (parameters.containsKey("ssl")
                && !"true".equals(parameters.get("ssl"))) {

            throw invalidConfiguration();
        }

        if (parameters.containsKey("sslrootcert")
                && parameters.get("sslrootcert").isBlank()) {

            throw invalidConfiguration();
        }

        validateTimeout(parameters, "connectTimeout");
        validateTimeout(parameters, "socketTimeout");
    }

    private static void validateTarget(String target) {

        if (target.isBlank()
                || target.contains("@")
                || target.contains("%")
                || target.contains("\\")
                || target.contains(",")
                || target.codePoints().anyMatch(
                        Character::isWhitespace
                )) {

            throw invalidConfiguration();
        }

        int separator = target.indexOf('/');

        if (separator <= 0
                || separator == target.length() - 1
                || target.indexOf('/', separator + 1) >= 0) {

            throw invalidConfiguration();
        }

        String host = target.substring(0, separator);

        String database = target.substring(separator + 1);

        if (!host.matches(
                "(?:[A-Za-z0-9.-]+|\\[[0-9A-Fa-f:]+\\])"
                        + "(?::[0-9]{1,5})?"
        )) {

            throw invalidConfiguration();
        }

        if (!database.matches("[A-Za-z0-9_-]+")) {

            throw invalidConfiguration();
        }

        int portSeparator = host.lastIndexOf(':');

        if (portSeparator >= 0
                && portSeparator > host.lastIndexOf(']')) {

            int port;

            try {

                port = Integer.parseInt(
                        host.substring(portSeparator + 1)
                );

            } catch (NumberFormatException exception) {

                throw invalidConfiguration();
            }

            if (port < 1 || port > 65535) {

                throw invalidConfiguration();
            }
        }
    }

    private static Map<String, String> parseParameters(
            String query) {

        Map<String, String> parameters =
                new HashMap<>();

        for (String parameter : query.split("&", -1)) {

            int separator = parameter.indexOf('=');

            if (separator <= 0) {

                throw invalidConfiguration();
            }

            String key = parameter.substring(
                    0,
                    separator
            );

            // Accept only canonical PostgreSQL JDBC names.
            // Reject encoded keys, alternate casing and
            // unapproved connection parameters.
            if (!ALLOWED_PARAMETERS.contains(key)) {

                throw invalidConfiguration();
            }

            String value;

            try {

                value = URLDecoder.decode(
                        parameter.substring(separator + 1),
                        StandardCharsets.UTF_8
                );

            } catch (IllegalArgumentException exception) {

                throw invalidConfiguration();
            }

            if (value.isBlank()
                    || value.codePoints().anyMatch(
                            Character::isISOControl
                    )
                    || value.contains("\uFFFD")) {

                throw invalidConfiguration();
            }

            // Reject duplicate parameters.
            if (parameters.putIfAbsent(key, value) != null) {

                throw invalidConfiguration();
            }
        }

        return parameters;
    }

    private static void validateTimeout(
            Map<String, String> parameters,
            String key) {

        if (!parameters.containsKey(key)) {

            return;
        }

        String value = parameters.get(key);

        if (!value.matches("[0-9]+")) {

            throw invalidConfiguration();
        }

        try {

            if (Integer.parseInt(value) <= 0) {

                throw invalidConfiguration();
            }

        } catch (NumberFormatException exception) {

            throw invalidConfiguration();
        }
    }

    private static IllegalStateException invalidConfiguration() {

        // Never include JDBC URLs or parameter values
        // in exception messages.
        return new IllegalStateException(
                "Invalid production PostgreSQL TLS configuration"
        );
    }
}