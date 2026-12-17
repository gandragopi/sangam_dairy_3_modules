package com.sangam.sangamdairybackend.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "support_messages")
public class SupportMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nullable for legacy messages without a reliable customer association.
    @Column(name = "customer_key")
    private String customerKey;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "customer_id", length = 255)
    private String customerId;


    // Nullable for legacy messages not reliably associated with a ticket.
    @Column(name = "ticket_id")
    private Long ticketId;

    @Column(name = "sender_admin_id")
    private Long senderAdminId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(nullable = false)
    private String sender;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public SupportMessage() {
    }

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCustomerKey() { return customerKey; }
    public void setCustomerKey(String customerKey) {
        this.customerKey = customerKey;
    }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public Long getSenderAdminId() { return senderAdminId; }
    public void setSenderAdminId(Long senderAdminId) {
        this.senderAdminId = senderAdminId;
    }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

}
