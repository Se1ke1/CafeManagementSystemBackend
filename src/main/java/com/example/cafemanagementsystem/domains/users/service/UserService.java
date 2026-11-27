package com.example.cafemanagementsystem.domains.users.service;

import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    public void loginNormalUser(UserPayloads.UserLogin payload) {
        String userId = payload.id();
        String password = payload.password();
        User user = userRepository.findByUsername(userId);
    }
}
