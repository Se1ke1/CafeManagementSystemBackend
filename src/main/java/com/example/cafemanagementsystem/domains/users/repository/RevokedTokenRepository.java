package com.example.cafemanagementsystem.domains.users.repository;

import com.example.cafemanagementsystem.domains.users.entity.RevokedToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, String> {
}