package com.sangam.sangamdairybackend.util;

import org.hibernate.exception.ConstraintViolationException;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public final class ProductDatabaseConflict {

    private static final String UNIQUE_VIOLATION = "23505";

    private static final String PRODUCT_IDENTITY_INDEX =
            "uq_products_normalized_identity";

    private ProductDatabaseConflict() {
    }

    public static boolean isDuplicateIdentity(Throwable exception) {

        Set<Throwable> visited = Collections.newSetFromMap(
                new IdentityHashMap<>());

        Throwable current = exception;

        while (current != null && visited.add(current)) {

            if (current instanceof ConstraintViolationException violation
                    && UNIQUE_VIOLATION.equals(violation.getSQLState())
                    && PRODUCT_IDENTITY_INDEX.equals(
                            violation.getConstraintName())) {

                return true;
            }

            current = current.getCause();
        }

        return false;
    }
}
