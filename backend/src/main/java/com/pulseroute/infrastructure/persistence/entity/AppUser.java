package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "app_users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", length = 64, nullable = false, unique = true)
    private String username;

    @Column(name = "password_hash", length = 255, nullable = false)
    private String passwordHash;

    @Column(name = "full_name_en", length = 128, nullable = false)
    private String fullNameEn;

    @Column(name = "full_name_fa", length = 128, nullable = false)
    private String fullNameFa;

    @Column(name = "role", length = 40, nullable = false)
    private String role;

    @Column(name = "warehouse_scope", length = 32)
    private String warehouseScope;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public AppUser() {
    }

    public AppUser(String username, String passwordHash, String fullNameEn, String fullNameFa,
                   String role, String warehouseScope, boolean active, Instant createdAt) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.fullNameEn = fullNameEn;
        this.fullNameFa = fullNameFa;
        this.role = role;
        this.warehouseScope = warehouseScope;
        this.active = active;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getFullNameEn() { return fullNameEn; }
    public void setFullNameEn(String fullNameEn) { this.fullNameEn = fullNameEn; }
    public String getFullNameFa() { return fullNameFa; }
    public void setFullNameFa(String fullNameFa) { this.fullNameFa = fullNameFa; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getWarehouseScope() { return warehouseScope; }
    public void setWarehouseScope(String warehouseScope) { this.warehouseScope = warehouseScope; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
