
package com.sangam.sangamdairybackend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@SuppressWarnings("all")
@Entity
@Table(name = "orders")
public class Order {
    @Column(
            name = "customer_id",
            length = 255
    )
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String customerId;

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String customerName;
    private String customerPhone;
    private String deliveryAddress;
    private Double totalAmount;
    private String status;
    private String paymentStatus;
    private String paymentMethod;
    private String transactionId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "order_date", nullable = false)
    private LocalDateTime orderDate;

    @Column(name = "order_key", nullable = false)
    private String orderKey;

    public Order() {
    }

    @PrePersist
    public void ensureCreatedAt() {

        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }

        if (this.orderDate == null) {
            this.orderDate = this.createdAt;
        }

        if (this.orderKey == null || this.orderKey.trim().isEmpty()) {
            this.orderKey = this.customerPhone != null
                    ? this.customerPhone
                    : (this.id != null ? this.id.toString() : "ORDER-" + System.currentTimeMillis());
        }

        if (this.status == null || this.status.trim().isEmpty()) {
            this.status = "PLACED";
        }

        if (this.paymentStatus == null || this.paymentStatus.trim().isEmpty()) {
            this.paymentStatus = "PENDING";
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public Double getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(Double totalAmount) {
        this.totalAmount = totalAmount;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getOrderDate() {
        return orderDate;
    }

    public void setOrderDate(LocalDateTime orderDate) {
        this.orderDate = orderDate;
    }

    public String getOrderKey() {
        if (orderKey != null) {
            return orderKey;
        }
        if (customerPhone != null) {
            return customerPhone;
        }
        return id != null ? id.toString() : null;
    }

    public void setOrderKey(String orderKey) {
        this.orderKey = orderKey;
    }

    // Helper compatibility methods

    public String getPhone() {
        return customerPhone;
    }

    public void setPhone(String phone) {
        this.customerPhone = phone;
    }

    public String getAddress() {
        return deliveryAddress;
    }

    public void setAddress(String address) {
        this.deliveryAddress = address;
    }
}
