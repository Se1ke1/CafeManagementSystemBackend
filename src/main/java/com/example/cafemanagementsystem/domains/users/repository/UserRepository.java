package com.example.cafemanagementsystem.domains.users.repository;

import com.example.cafemanagementsystem.domains.users.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

/** findById(아이디)는 JpaRepository가 이미 제공합니다. */
public interface UserRepository extends JpaRepository<User, String> {
}