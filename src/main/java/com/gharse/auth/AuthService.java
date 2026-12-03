package com.gharse.auth;

import com.gharse.auth.dto.AuthResponse;
import com.gharse.auth.dto.LoginRequest;
import com.gharse.auth.dto.RegisterRequest;
import com.gharse.common.exception.ConflictException;
import com.gharse.common.exception.UnauthorizedException;
import com.gharse.seller.SellerProfileRepository;
import com.gharse.user.User;
import com.gharse.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository users;
    private final SellerProfileRepository sellers;
    private final PasswordEncoder encoder;
    private final JwtUtil jwt;

    public AuthService(UserRepository users, SellerProfileRepository sellers,
                       PasswordEncoder encoder, JwtUtil jwt) {
        this.users = users;
        this.sellers = sellers;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public AuthResponse register(RegisterRequest req) {
        if (users.existsByPhone(req.phone())) {
            throw new ConflictException("Phone number already registered.");
        }
        if (req.email() != null && !req.email().isBlank() && users.existsByEmail(req.email())) {
            throw new ConflictException("Email already registered.");
        }
        User user = new User();
        user.setName(req.name());
        user.setPhone(req.phone());
        user.setEmail(req.email() == null || req.email().isBlank() ? null : req.email());
        user.setPasswordHash(encoder.encode(req.password()));
        user.setRole("USER");
        users.save(user);
        return issueFor(user);
    }

    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmailOrPhone(req.identifier(), req.identifier())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials."));
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid credentials.");
        }
        return issueFor(user);
    }

    /** Issues a fresh token with the role derived from the database right now. */
    public AuthResponse issueFor(User user) {
        String role = resolveRole(user);
        String token = jwt.generate(user.getId(), role);
        return new AuthResponse(token, role, user.getId(), user.getName());
    }

    /**
     * Who is making this request, according to the database right now. The login token only
     * tells us the user id; the role is looked up here on every authenticated request.
     * Empty if the user no longer exists.
     */
    @Transactional(readOnly = true)
    public Optional<AuthenticatedUser> loadAuthenticatedUser(Long userId) {
        return users.findById(userId).map(u -> new AuthenticatedUser(u.getId(), resolveRole(u)));
    }

    /** Role is derived from the database, never from what the client claims. */
    public String resolveRole(User user) {
        if ("ADMIN".equals(user.getRole())) return "ADMIN";
        if (sellers.existsByUserId(user.getId())) return "SELLER";
        return "BUYER";
    }
}
