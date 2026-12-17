package com.sangam.sangamdairybackend.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupportTimestampSerializationTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void supportMessageTimestampSerializesAsUtcWithMicrosecondPrecision() {

        Instant timestamp =
                Instant.parse("2026-12-17T10:15:30.123456Z");

        var response = new SupportMessageResponse(
                1L,
                2L,
                "test-customer",
                "ADMIN",
                1001L,
                "Synthetic support message",
                timestamp
        );

        var json = mapper.readTree(
                mapper.writeValueAsString(response)
        );

        assertTrue(json.get("createdAt").isString());

        assertEquals(
                "2026-12-17T10:15:30.123456Z",
                json.get("createdAt").asString()
        );
    }

    @Test
    void supportTicketTimestampsSerializeAsUtcWithMicrosecondPrecision() {

        Instant created =
                Instant.parse("2026-12-17T10:15:30.123456Z");

        Instant updated =
                Instant.parse("2026-12-17T10:16:30.234567Z");

        Instant resolved =
                Instant.parse("2026-12-17T10:17:30.345678Z");

        Instant closed =
                Instant.parse("2026-12-17T10:18:30.456789Z");

        var response = new SupportTicketResponse(
                1L,
                "test-customer",
                "Synthetic Customer",
                "customer@example.test",
                "INTEGRATION_TEST",
                "Timestamp test",
                "Synthetic description",
                "CLOSED",
                1001L,
                created,
                updated,
                resolved,
                closed
        );

        var json = mapper.readTree(
                mapper.writeValueAsString(response)
        );

        assertEquals(created.toString(),
                json.get("createdAt").asString());

        assertEquals(updated.toString(),
                json.get("updatedAt").asString());

        assertEquals(resolved.toString(),
                json.get("resolvedAt").asString());

        assertEquals(closed.toString(),
                json.get("closedAt").asString());
    }
}
