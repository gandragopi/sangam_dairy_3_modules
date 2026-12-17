package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Offer;
import com.sangam.sangamdairybackend.repository.OfferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfferControllerTest {

    private OfferRepository repository;
    private OfferController controller;

    @BeforeEach
    void setUp() {
        repository = mock(OfferRepository.class);
        controller = new OfferController(repository);
    }

    @Test
    void shouldUseActiveOnlyQueryForPublicListing() {
        Offer active = createOffer("ACTIVE_TEST");

        when(repository.findAllByActiveTrue())
                .thenReturn(List.of(active));

        assertEquals(List.of(active), controller.getAllOffers());

        verify(repository).findAllByActiveTrue();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldReturnEmptyListWhenNoActiveOffersExist() {
        when(repository.findAllByActiveTrue())
                .thenReturn(List.of());

        assertTrue(controller.getAllOffers().isEmpty());

        verify(repository).findAllByActiveTrue();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldReturnActiveOfferForExactCode() {
        Offer active = createOffer("ACTIVE_TEST");

        when(repository.findByCodeAndActiveTrue("ACTIVE_TEST"))
                .thenReturn(Optional.of(active));

        assertSame(active, controller.verifyOffer("ACTIVE_TEST"));

        verify(repository).findByCodeAndActiveTrue("ACTIVE_TEST");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldRejectInactiveOfferCode() {
        when(repository.findByCodeAndActiveTrue("INACTIVE_TEST"))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.verifyOffer("INACTIVE_TEST")
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Offer not found.", exception.getReason());

        verify(repository).findByCodeAndActiveTrue("INACTIVE_TEST");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldRejectUnknownOfferCode() {
        when(repository.findByCodeAndActiveTrue("UNKNOWN_TEST"))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.verifyOffer("UNKNOWN_TEST")
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Offer not found.", exception.getReason());

        verify(repository).findByCodeAndActiveTrue("UNKNOWN_TEST");
        verifyNoMoreInteractions(repository);
    }

    private Offer createOffer(String code) {
        Offer offer = new Offer();
        offer.setCode(code);
        offer.setTitle("Synthetic test offer");
        offer.setDescription("Offer visibility regression test");
        offer.setDiscountAmount(new BigDecimal("10.00"));
        offer.setMinOrderValue(new BigDecimal("100.00"));
        offer.setActive(true);
        return offer;
    }
}
