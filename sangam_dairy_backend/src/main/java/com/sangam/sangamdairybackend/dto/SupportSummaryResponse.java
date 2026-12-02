package com.sangam.sangamdairybackend.dto;

public record SupportSummaryResponse(
        long totalTickets,
        long openTickets,
        long inProgressTickets,
        long resolvedTickets,
        long closedTickets,
        long assignedTickets,
        long unassignedTickets
) {
}