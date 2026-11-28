package com.lifeledger.auth.web;

import com.lifeledger.auth.dto.LoginRequest;
import com.lifeledger.auth.dto.ProfileResponse;
import com.lifeledger.auth.dto.RegisterRequest;
import com.lifeledger.auth.dto.TokenResponse;
import com.lifeledger.auth.dto.UpdateProfileRequest;
import com.lifeledger.auth.security.JwtAuthenticationFilter;
import com.lifeledger.auth.security.JwtService.TokenClaims;
import com.lifeledger.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Auth", description = "Register, log in and out, and manage your own profile")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @Operation(summary = "Create a SELLER or BUYER account (public)")
    @PostMapping("/register")
    public ResponseEntity<ProfileResponse> register(@Valid @RequestBody RegisterRequest request) {
        ProfileResponse created = auth.register(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/v1/auth/me").build().toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Log in and get a JWT access token (public)",
            description = "Send it as 'Authorization: Bearer <accessToken>'; it is valid for 1 hour")
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    @Operation(summary = "Log out: the current token is revoked")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestAttribute(name = JwtAuthenticationFilter.TOKEN_CLAIMS, required = false) TokenClaims claims) {
        auth.logout(claims);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Your own profile")
    @GetMapping("/me")
    public ProfileResponse me() {
        return auth.me();
    }

    @Operation(summary = "Change your name and, optionally, your password (send currentPassword and newPassword)")
    @PutMapping("/me")
    public ProfileResponse updateMe(@Valid @RequestBody UpdateProfileRequest request) {
        return auth.updateMe(request);
    }
}
