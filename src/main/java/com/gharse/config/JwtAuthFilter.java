package com.gharse.config;

import com.gharse.auth.AuthService;
import com.gharse.auth.AuthenticatedUser;
import com.gharse.auth.JwtUtil;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Runs on every request. The token is used only to learn WHO the caller is (the user id).
 * The role is then loaded from the database, so a stale or tampered "role" claim in the
 * token has no effect.
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final JwtUtil jwt;
    private final AuthService auth;

    public JwtAuthFilter(JwtUtil jwt, AuthService auth) {
        this.jwt = jwt;
        this.auth = auth;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIX)) {
            jwt.parse(header.substring(PREFIX.length()).trim())
                    .flatMap(this::userIdOf)
                    .flatMap(auth::loadAuthenticatedUser)
                    .ifPresent(user -> {
                        var authentication = new UsernamePasswordAuthenticationToken(
                                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role())));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
        }
        // Invalid token, unknown user or no token: continue unauthenticated.
        // The chain returns 401 for protected routes.
        chain.doFilter(request, response);
    }

    private Optional<Long> userIdOf(Claims claims) {
        try {
            return Optional.of(Long.valueOf(claims.getSubject()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
