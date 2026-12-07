package com.sangam.sangamdairybackend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "support_tickets")
public class SupportTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String category;
    private String subject;

    @Column(columnDefinition = "TEXT")
    private String description;

    // Nullable for legacy tickets with unknown customer association.
    @Column(name = "customer_key")
    private String customerKey;

    // Nullable for legacy tickets; new tickets must be OPEN.
    private String status;

    @Column(name = "assigned_admin_id")
    private Long assignedAdminId;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    public SupportTicket() {
    }

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }

        normalizeTimestamps();
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        normalizeTimestamps();
    }

    private void normalizeTimestamps() {
        createdAt = toMicroseconds(createdAt);
        updatedAt = toMicroseconds(updatedAt);
        resolvedAt = toMicroseconds(resolvedAt);
        closedAt = toMicroseconds(closedAt);
    }

    private static Instant toMicroseconds(Instant timestamp) {
        return timestamp == null
                ? null
                : timestamp.truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCustomerKey() { return customerKey; }
    public void setCustomerKey(String customerKey) { this.customerKey = customerKey; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Long getAssignedAdminId() { return assignedAdminId; }
    public void setAssignedAdminId(Long assignedAdminId) {
        this.assignedAdminId = assignedAdminId;
    }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }

    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
}