package com.gharse.config;

import com.gharse.auth.AuthService;
import com.gharse.auth.AuthenticatedUser;
import com.gharse.auth.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Plain unit test of the filter: no Spring context, no database. */
class JwtAuthFilterTest {

    private final String secret = UUID.randomUUID() + UUID.randomUUID().toString();
    private final JwtUtil jwt = new JwtUtil(secret);
    private AuthService auth;
    private JwtAuthFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        auth = mock(AuthService.class);
        filter = new JwtAuthFilter(jwt, auth);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private MockFilterChain call(String authorizationHeader) throws Exception {
        var request = new MockHttpServletRequest();
        if (authorizationHeader != null) request.addHeader("Authorization", authorizationHeader);
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        return chain;
    }

    private static AuthenticatedUser principal(Authentication a) {
        return (AuthenticatedUser) a.getPrincipal();
    }

    @Test
    void roleComesFromDatabaseNotFromToken_staleBuyerBecomesSeller() throws Exception {
        when(auth.loadAuthenticatedUser(7L)).thenReturn(Optional.of(new AuthenticatedUser(7L, "SELLER")));
        call("Bearer " + jwt.generate(7L, "BUYER"));
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        assertEquals("SELLER", principal(a).role());
        assertTrue(a.getAuthorities().stream().anyMatch(g -> g.getAuthority().equals("ROLE_SELLER")));
        assertTrue(a.getAuthorities().stream().noneMatch(g -> g.getAuthority().equals("ROLE_BUYER")));
    }

    @Test
    void roleComesFromDatabaseNotFromToken_staleAdminLosesAccess() throws Exception {
        when(auth.loadAuthenticatedUser(8L)).thenReturn(Optional.of(new AuthenticatedUser(8L, "BUYER")));
        call("Bearer " + jwt.generate(8L, "ADMIN"));
        assertEquals("BUYER", principal(SecurityContextHolder.getContext().getAuthentication()).role());
    }

    @Test
    void userMissingFromDatabaseStaysUnauthenticatedButRequestContinues() throws Exception {
        when(auth.loadAuthenticatedUser(9L)).thenReturn(Optional.empty());
        var chain = call("Bearer " + jwt.generate(9L, "BUYER"));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest(), "request must still reach the chain (it answers 401 later)");
    }

    @Test
    void invalidTokenDoesNotTouchTheDatabase() throws Exception {
        call("Bearer not-a-jwt");
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(auth);
    }

    @Test
    void tokenSignedWithAnotherSecretIsIgnored() throws Exception {
        String foreign = new JwtUtil(UUID.randomUUID() + UUID.randomUUID().toString()).generate(7L, "ADMIN");
        call("Bearer " + foreign);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(auth);
    }

    @Test
    void missingOrWrongSchemeHeaderIsIgnored() throws Exception {
        call(null);
        call("Basic abc");
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(auth);
    }

    @Test
    void nonNumericSubjectIsIgnoredNotAnError() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder().subject("abc").claim("role", "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
        call("Bearer " + token);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(auth);
    }
}
