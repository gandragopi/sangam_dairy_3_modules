package com.sangam.sangamdairybackend.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private static final String SENSITIVE_MESSAGE =
            "Sensitive internal database information";

    private GlobalExceptionHandler handler;

    @BeforeEach
    void setUp() {

        handler = new GlobalExceptionHandler();
    }

    @Test
    void illegalArgumentReturnsSanitizedBadRequest() {

        ResponseEntity<Map<String, String>> response =
                handler.handleIllegalArgument(
                        new IllegalArgumentException(
                                SENSITIVE_MESSAGE
                        )
                );

        assertSecureResponse(
                response,
                400,
                "Invalid request."
        );
    }

    @Test
    void illegalArgumentWithoutMessageIsHandled() {

        ResponseEntity<Map<String, String>> response =
                handler.handleIllegalArgument(
                        new IllegalArgumentException()
                );

        assertSecureResponse(
                response,
                400,
                "Invalid request."
        );
    }

    @Test
    void missingResourceReturnsSanitizedNotFound() {

        ResponseEntity<Map<String, String>> response =
                handler.handleNotFound(
                        new NoSuchElementException(
                                SENSITIVE_MESSAGE
                        )
                );

        assertSecureResponse(
                response,
                404,
                "Resource not found."
        );
    }

    @Test
    void missingResourceWithoutMessageIsHandled() {

        ResponseEntity<Map<String, String>> response =
                handler.handleNotFound(
                        new NoSuchElementException()
                );

        assertSecureResponse(
                response,
                404,
                "Resource not found."
        );
    }

    @ParameterizedTest
    @CsvSource({
            "400, Invalid request.",
            "401, Authentication required.",
            "403, Access denied.",
            "404, Resource not found.",
            "405, Method not allowed.",
            "409, Request conflicts with current data.",
            "413, Request is too large.",
            "415, Unsupported media type.",
            "422, Request could not be processed.",
            "429, Too many requests.",
            "502, Upstream service unavailable.",
            "503, Service temporarily unavailable.",
            "504, Upstream service timed out.",
            "500, An internal service error occurred.",
            "501, An internal service error occurred.",
            "507, An internal service error occurred.",
            "418, Request could not be completed."
    })
    void responseStatusIsPreservedAndMessageIsSanitized(
            int status,
            String expectedMessage) {

        ResponseStatusException exception =
                new ResponseStatusException(
                        HttpStatusCode.valueOf(status),
                        SENSITIVE_MESSAGE
                );

        ResponseEntity<Map<String, String>> response =
                handler.handleResponseStatus(exception);

        assertSecureResponse(
                response,
                status,
                expectedMessage
        );
    }

    @Test
    void responseStatusWithoutReasonIsHandled() {

        ResponseEntity<Map<String, String>> response =
                handler.handleResponseStatus(
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN
                        )
                );

        assertSecureResponse(
                response,
                403,
                "Access denied."
        );
    }

    @Test
    void nestedExceptionDetailsAreNotExposed() {

        ResponseStatusException exception =
                new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        SENSITIVE_MESSAGE,
                        new IllegalStateException(
                                "Private connection configuration"
                        )
                );

        ResponseEntity<Map<String, String>> response =
                handler.handleResponseStatus(exception);

        assertSecureResponse(
                response,
                503,
                "Service temporarily unavailable."
        );

        assertFalse(
                response.getBody().toString().contains(
                        "Private connection configuration"
                )
        );
    }

    @Test
    void retryAfterHeaderIsPreserved() {

        ResponseStatusException exception =
                new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        SENSITIVE_MESSAGE
                ) {

                    @Override
                    public HttpHeaders getHeaders() {

                        HttpHeaders headers = new HttpHeaders();

                        headers.set(
                                HttpHeaders.RETRY_AFTER,
                                "60"
                        );

                        return headers;
                    }
                };

        ResponseEntity<Map<String, String>> response =
                handler.handleResponseStatus(exception);

        assertSecureResponse(
                response,
                429,
                "Too many requests."
        );

        assertEquals(
                "60",
                response.getHeaders().getFirst(
                        HttpHeaders.RETRY_AFTER
                )
        );
    }

    @Test
    void authenticationChallengeHeaderIsPreserved() {

        ResponseStatusException exception =
                new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        SENSITIVE_MESSAGE
                ) {

                    @Override
                    public HttpHeaders getHeaders() {

                        HttpHeaders headers = new HttpHeaders();

                        headers.set(
                                HttpHeaders.WWW_AUTHENTICATE,
                                "Bearer"
                        );

                        return headers;
                    }
                };

        ResponseEntity<Map<String, String>> response =
                handler.handleResponseStatus(exception);

        assertSecureResponse(
                response,
                401,
                "Authentication required."
        );

        assertEquals(
                "Bearer",
                response.getHeaders().getFirst(
                        HttpHeaders.WWW_AUTHENTICATE
                )
        );
    }

    @Test
    void exceptionCacheHeaderIsOverriddenByNoStore() {

        ResponseStatusException exception =
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        SENSITIVE_MESSAGE
                ) {

                    @Override
                    public HttpHeaders getHeaders() {

                        HttpHeaders headers = new HttpHeaders();

                        headers.setCacheControl(
                                "public, max-age=3600"
                        );

                        return headers;
                    }
                };

        ResponseEntity<Map<String, String>> response =
                handler.handleResponseStatus(exception);

        assertSecureResponse(
                response,
                404,
                "Resource not found."
        );
    }

    private static void assertSecureResponse(
            ResponseEntity<Map<String, String>> response,
            int expectedStatus,
            String expectedMessage) {

        assertNotNull(response);

        assertEquals(
                expectedStatus,
                response.getStatusCode().value()
        );

        assertEquals(
                Map.of("error", expectedMessage),
                response.getBody()
        );

        assertEquals(
                "no-store",
                response.getHeaders().getCacheControl()
        );

        assertFalse(
                response.getBody().toString().contains(
                        SENSITIVE_MESSAGE
                )
        );
    }
}
