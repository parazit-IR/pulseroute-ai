package com.pulseroute.infrastructure.security;

public record AuthenticatedActor(
        String username,
        String role,
        String fullNameEn,
        String fullNameFa,
        String warehouseScope
) {
    public static AuthenticatedActor systemActor() {
        return new AuthenticatedActor("system", "ADMIN", "System Core", "هسته سامانه", null);
    }
}
