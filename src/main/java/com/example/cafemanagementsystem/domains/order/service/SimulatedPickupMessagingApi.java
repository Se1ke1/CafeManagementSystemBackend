package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.domains.order.entity.SimulatedPickupMessage;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.NotificationChoice;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SimulatedPickupMessagingApi {
    private final EntityManager entities;

    /** The simulated provider accepts a message by storing it in its local inbox. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void send(UUID orderId, NotificationChoice recipient, Instant acceptedAt) {
        entities.persist(new SimulatedPickupMessage(orderId, recipient, acceptedAt));
    }
}
