package com.example.cafemanagementsystem.domains.users.repository;

import com.example.cafemanagementsystem.domains.users.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByActiveUsernameAndStateTrue(String username);

    Optional<User> findByIdAndStateTrue(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id and u.state = true")
    Optional<User> lockActiveById(@Param("id") UUID id);
}
