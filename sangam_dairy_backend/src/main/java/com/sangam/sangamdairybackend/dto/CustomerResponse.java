package com.sangam.sangamdairybackend.dto;

import java.time.LocalDateTime;

public class CustomerResponse {

    private String id;
    private String name;
    private String email;
    private String phone;
    private String city;
    private Integer totalOrders;
    private Double totalSpent;
    private LocalDateTime joinedDate;
    private Boolean active;

    public CustomerResponse() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public Integer getTotalOrders() { return totalOrders; }
    public void setTotalOrders(Integer totalOrders) {
        this.totalOrders = totalOrders;
    }

    public Double getTotalSpent() { return totalSpent; }
    public void setTotalSpent(Double totalSpent) {
        this.totalSpent = totalSpent;
    }

    public LocalDateTime getJoinedDate() { return joinedDate; }
    public void setJoinedDate(LocalDateTime joinedDate) {
        this.joinedDate = joinedDate;
    }

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}