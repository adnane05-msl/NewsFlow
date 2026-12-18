package com.newsflow.service;

import com.newsflow.dto.AdminProfileDto;
import com.newsflow.dto.LoginRequest;
import com.newsflow.dto.LoginResponse;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Admin;
import com.newsflow.repository.AdminRepository;
import com.newsflow.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final AdminRepository adminRepository;
    private final JwtService jwtService;
    private final ReferenceMapper referenceMapper;

    public AuthService(
            AuthenticationManager authenticationManager,
            AdminRepository adminRepository,
            JwtService jwtService,
            ReferenceMapper referenceMapper
    ) {
        this.authenticationManager = authenticationManager;
        this.adminRepository = adminRepository;
        this.jwtService = jwtService;
        this.referenceMapper = referenceMapper;
    }

    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.password())
        );

        Admin admin = adminRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Compte administrateur introuvable."));

        String token = jwtService.generateToken(admin.getEmail(), admin.getRole(), admin.getName());
        return new LoginResponse(token, jwtService.getExpirationMs(), referenceMapper.toDto(admin));
    }

    public AdminProfileDto getCurrentAdmin(String email) {
        Admin admin = adminRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Compte administrateur introuvable."));
        return referenceMapper.toDto(admin);
    }
}
