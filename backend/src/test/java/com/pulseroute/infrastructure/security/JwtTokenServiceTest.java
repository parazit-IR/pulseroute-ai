package com.pulseroute.infrastructure.security;

import com.pulseroute.infrastructure.config.PulseRouteProperties;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceTest {

    @Test
    void issuesAndValidatesJwtPreservingActorClaims() {
        PulseRouteProperties props = new PulseRouteProperties();
        JwtTokenService service = new JwtTokenService(props);

        AuthenticatedActor actor = new AuthenticatedActor(
                "manager", "LOGISTICS_MANAGER", "Sara Mohammadi", "سارا محمدی", null
        );
        String token = service.issueToken(actor);
        assertNotNull(token);
        assertFalse(token.isBlank());

        Optional<AuthenticatedActor> parsed = service.parseToken(token);
        assertTrue(parsed.isPresent());
        assertEquals("manager", parsed.get().username());
        assertEquals("LOGISTICS_MANAGER", parsed.get().role());
        assertEquals("Sara Mohammadi", parsed.get().fullNameEn());
        assertEquals("سارا محمدی", parsed.get().fullNameFa());
    }

    @Test
    void rejectsTamperedOrExpiredTokens() {
        PulseRouteProperties props = new PulseRouteProperties();
        JwtTokenService service = new JwtTokenService(props);

        String token = service.issueToken(new AuthenticatedActor("admin", "ADMIN", "Ali", "علی", null));
        String tampered = token.substring(0, token.length() - 4) + "XXXX";

        assertTrue(service.parseToken(tampered).isEmpty());
        assertTrue(service.parseToken("not.a.jwt").isEmpty());
        assertTrue(service.parseToken("").isEmpty());

        PulseRouteProperties expiredProps = new PulseRouteProperties();
        expiredProps.getSecurity().setJwtExpirationSeconds(-10L);
        JwtTokenService expiredService = new JwtTokenService(expiredProps);
        String expiredToken = expiredService.issueToken(new AuthenticatedActor("admin", "ADMIN", "Ali", "علی", null));
        assertTrue(service.parseToken(expiredToken).isEmpty());
    }
}
