package com.sangam.sangamdairybackend;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sangam.sangamdairybackend.dto.SupportMessageResponse;
import com.sangam.sangamdairybackend.dto.SupportTicketResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseSafetyInitializer.class)
class SupportTimestampSerializationTests {

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void supportTicketTimestampsSerializeAsUtcInstants() throws Exception {
        Instant timestamp = Instant.parse("2026-12-03T10:00:00.123456Z");

        SupportTicketResponse response = new SupportTicketResponse(
                1L, "customer-1", "Test Customer", "test@example.com",
                "Delivery", "Test subject", "Test description", "OPEN",
                null, timestamp, timestamp, null, null
        );

        String json = objectMapper.writeValueAsString(response);

        assertThat(json).contains("\"createdAt\":\"2026-12-03T10:00:00.123456Z\"");
        assertThat(json).contains("\"updatedAt\":\"2026-12-03T10:00:00.123456Z\"");
        assertThat(json).contains("\"resolvedAt\":null");
        assertThat(json).contains("\"closedAt\":null");
    }

    @Test
    void supportMessageTimestampSerializesAsUtcInstant() throws Exception {
        Instant timestamp = Instant.parse("2026-12-03T10:00:00.123456Z");

        SupportMessageResponse response = new SupportMessageResponse(
                1L, 1L, "customer-1", "CUSTOMER", null,
                "Test message", timestamp
        );

        String json = objectMapper.writeValueAsString(response);

        assertThat(json).contains("\"createdAt\":\"2026-12-03T10:00:00.123456Z\"");
    }
}