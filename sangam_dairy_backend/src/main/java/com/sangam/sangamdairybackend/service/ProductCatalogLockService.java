package com.sangam.sangamdairybackend.service;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Profile("(local | test) & !prod")
public class ProductCatalogLockService {

    /*
     * Reserved PostgreSQL advisory lock identifier
     * for complete product catalog imports.
     *
     * Namespace: 1396982084
     * Resource: 1
     */
    private static final int LOCK_NAMESPACE = 1396982084;

    private static final int PRODUCT_CATALOG_LOCK = 1;

    private final JdbcTemplate jdbcTemplate;

    public ProductCatalogLockService(
            JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void acquireCatalogLock() {

        if (!TransactionSynchronizationManager
                .isActualTransactionActive()) {

            throw new IllegalStateException(
                    "Product catalog lock requires an active transaction.");
        }

        jdbcTemplate.queryForObject(
                """
                SELECT pg_catalog.set_config(
                    'lock_timeout',
                    '10s',
                    true
                )
                """,
                String.class);

        jdbcTemplate.query(
                """
                SELECT pg_catalog.pg_advisory_xact_lock(
                    ?,
                    ?
                )
                """,
                resultSet -> {

                    if (!resultSet.next()) {

                        throw new IllegalStateException(
                                "Product catalog lock query returned no result.");
                    }

                    return Boolean.TRUE;
                },
                LOCK_NAMESPACE,
                PRODUCT_CATALOG_LOCK);
    }
}
