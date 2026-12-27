package org.bulbaseros.audit.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias de {@link JwtAuthenticationFilter}.
 */
class JwtAuthenticationFilterTest {

    private static final String VALID_SECRET = "test-secret-key-with-at-least-32-characters-long";

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void constructor_rechazaSecretoDemasiadoCortoConMensajeExplicito() {
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new JwtAuthenticationFilter("change-me-jwt-secret"));

        assertTrue(ex.getMessage().contains("32 bytes"));
    }

    @Test
    void doFilter_autenticaTokenValidoConRolAuditor() throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(VALID_SECRET);
        String token = Jwts.builder()
                .subject("auditor@urbanpulse.es")
                .claim("role", "AUDITOR")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(VALID_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertEquals("auditor@urbanpulse.es", authentication.getName());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_AUDITOR".equals(authority.getAuthority())));
    }

    @Test
    void doFilter_ignoraTokenInvalido() throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(VALID_SECRET);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token-invalido");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
