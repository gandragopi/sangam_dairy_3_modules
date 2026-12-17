package com.sangam.sangamdairybackend.util;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductDatabaseConflictTest {

    private ConstraintViolationException violation(
            String sqlState,
            String constraintName) {

        ConstraintViolationException exception =
                mock(ConstraintViolationException.class);

        when(exception.getSQLState()).thenReturn(sqlState);

        when(exception.getConstraintName())
                .thenReturn(constraintName);

        return exception;
    }

    @Test
    void recognizesProductIdentityViolation() {

        assertTrue(ProductDatabaseConflict.isDuplicateIdentity(
                violation(
                        "23505",
                        "uq_products_normalized_identity")));
    }

    @Test
    void recognizesWrappedProductIdentityViolation() {

        Throwable exception = new DataIntegrityViolationException(
                "Database conflict",
                violation(
                        "23505",
                        "uq_products_normalized_identity"));

        assertTrue(
                ProductDatabaseConflict.isDuplicateIdentity(exception));
    }

    @Test
    void rejectsUnrelatedUniqueViolation() {

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(
                violation("23505", "products_pkey")));
    }

    @Test
    void rejectsDifferentSqlState() {

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(
                violation(
                        "23514",
                        "uq_products_normalized_identity")));
    }

    @Test
    void rejectsMissingConstraintName() {

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(
                violation("23505", null)));
    }

    @Test
    void rejectsMissingSqlState() {

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(
                violation(
                        null,
                        "uq_products_normalized_identity")));
    }

    @Test
    void rejectsUnrelatedException() {

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(
                new IllegalStateException("Unexpected error")));
    }

    @Test
    void rejectsNullException() {

        assertFalse(
                ProductDatabaseConflict.isDuplicateIdentity(null));
    }

    @Test
    void doesNotTrustExceptionMessageAlone() {

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(
                new DataIntegrityViolationException(
                        "23505 uq_products_normalized_identity")));
    }
}
