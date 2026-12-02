package com.wormless.services;

import com.wormless.dto.request.LoginRequest;
import com.wormless.dto.request.RegisterRequest;
import com.wormless.dto.response.LoginResponse;
import com.wormless.entities.User;
import com.wormless.entities.enums.Role;
import com.wormless.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public void registrar(RegisterRequest request) {
        if (request.email() == null || request.password() == null) {
            throw new IllegalArgumentException("email e password sao obrigatorios");
        }

        User user = new User(request.email(), passwordEncoder.encode(request.password()), Role.CLIENT);
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new IllegalArgumentException("email ou senha invalidos"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new IllegalArgumentException("email ou senha invalidos");
        }

        String token = jwtService.generateToken(user);
        return new LoginResponse(token, user.getRole().name());
    }

    @Transactional(readOnly = true)
    public User buscarPorEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Usuário autenticado não encontrado."));
    }
}
