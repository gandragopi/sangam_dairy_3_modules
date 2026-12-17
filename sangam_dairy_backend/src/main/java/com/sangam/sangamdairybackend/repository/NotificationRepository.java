package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

@SuppressWarnings("all")
public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByCustomerKey(String customerKey);

    java.util.List<Notification>
        findByCustomerIdOrderByIdDesc(String customerId);

    java.util.Optional<Notification>
        findByIdAndCustomerId(Long id, String customerId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("""
        DELETE FROM Notification n
        WHERE n.id = :id
          AND n.customerId = :customerId
        """)
    int deleteOwnedNotification(
        @org.springframework.data.repository.query.Param("id")
        Long id,
        @org.springframework.data.repository.query.Param("customerId")
        String customerId
    );
}
