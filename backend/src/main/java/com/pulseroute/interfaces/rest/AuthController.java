package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.AuditService;
import com.pulseroute.infrastructure.persistence.entity.AppUser;
import com.pulseroute.infrastructure.persistence.repository.AppUserRepository;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.CorrelationIdHolder;
import com.pulseroute.infrastructure.security.JwtTokenService;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AuditService auditService;

    public AuthController(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            AuditService auditService
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.auditService = auditService;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, Object> body) {
        String username = body.get("username") != null ? body.get("username").toString().trim() : "";
        String password = body.get("password") != null ? body.get("password").toString() : "";

        AppUser user = appUserRepository.findByUsername(username).orElse(null);
        if (user == null || !user.isActive() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", "INVALID_CREDENTIALS");
            err.put("message", "Invalid username or password");
            err.put("correlationId", CorrelationIdHolder.getOrGenerate());
            err.put("timestamp", Instant.now().toString());
            err.put("details", List.of("Invalid credentials"));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(err);
        }

        AuthenticatedActor actor = new AuthenticatedActor(
                user.getUsername(), user.getRole(), user.getFullNameEn(), user.getFullNameFa(), user.getWarehouseScope()
        );
        String token = jwtTokenService.issueToken(actor);

        auditService.recordAs(actor, "AUTH", "USER_LOGIN", "USER", user.getUsername(),
                Map.of("role", user.getRole()));

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("token", token);
        resp.put("username", user.getUsername());
        resp.put("fullNameEn", user.getFullNameEn());
        resp.put("fullNameFa", user.getFullNameFa());
        resp.put("role", user.getRole());
        resp.put("expiresInSeconds", jwtTokenService.getExpirationSeconds());
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("username", actor.username());
        resp.put("fullNameEn", actor.fullNameEn());
        resp.put("fullNameFa", actor.fullNameFa());
        resp.put("role", actor.role());
        return resp;
    }
}
