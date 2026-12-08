package com.example.cafemanagementsystem.domains.order.repository;

import com.example.cafemanagementsystem.domains.order.entity.Order;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Date;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    @Modifying
    @Query("""
            update Order o set o.kitchenStatus = :next, o.kitchenVersion = o.kitchenVersion + 1,
                o.updatedAt = :updatedAt, o.cancelReason = :reason
            where o.id = :id and o.state = true and o.kitchenVersion = :version and o.kitchenStatus = :previous
            """)
    int transition(UUID id, long version, KitchenStatus previous, KitchenStatus next, Date updatedAt, String reason);

    interface Progress {
        KitchenStatus getStatus();
        long getVersion();
        Date getUpdatedAt();
    }

    interface KitchenProgress extends Progress {
        UUID getOwnerId();
    }

    @Query("""
            select o.kitchenStatus as status, o.kitchenVersion as version, o.updatedAt as updatedAt, a.owner.id as ownerId
            from Order o left join CheckoutAttempt a on a.order = o where o.id = :id and o.state = true
            """)
    Optional<KitchenProgress> findProgress(UUID id);

    @Query("""
            select o.kitchenStatus as status, o.kitchenVersion as version,
                   case when o.kitchenVersion = 1 then a.paidAt
                        else coalesce(a.refundedAt, o.updatedAt) end as updatedAt
            from CheckoutAttempt a join a.order o
            where (a.owner.id = :member or a.kioskSessionId = :guest) and o.id = :id and o.state = true
            """)
    Optional<Progress> findCustomerProgress(UUID member, UUID guest, UUID id);
}
