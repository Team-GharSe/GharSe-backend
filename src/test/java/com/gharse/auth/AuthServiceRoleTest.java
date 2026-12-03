package com.gharse.auth;

import com.gharse.seller.SellerProfileRepository;
import com.gharse.user.User;
import com.gharse.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Unit test of how the role is worked out from the database (repositories are fakes). */
class AuthServiceRoleTest {

    private UserRepository users;
    private SellerProfileRepository sellers;
    private AuthService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        sellers = mock(SellerProfileRepository.class);
        service = new AuthService(users, sellers, mock(PasswordEncoder.class), mock(JwtUtil.class));
    }

    private User user(long id, String storedRole) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setRole(storedRole);
        return u;
    }

    @Test
    void plainUserWithoutSellerProfileIsBuyer() {
        when(users.findById(1L)).thenReturn(Optional.of(user(1L, "USER")));
        when(sellers.existsByUserId(1L)).thenReturn(false);
        assertEquals(new AuthenticatedUser(1L, "BUYER"), service.loadAuthenticatedUser(1L).orElseThrow());
    }

    @Test
    void userWithSellerProfileIsSeller() {
        when(users.findById(2L)).thenReturn(Optional.of(user(2L, "USER")));
        when(sellers.existsByUserId(2L)).thenReturn(true);
        assertEquals("SELLER", service.loadAuthenticatedUser(2L).orElseThrow().role());
    }

    @Test
    void storedAdminIsAdminEvenWithSellerProfile() {
        when(users.findById(3L)).thenReturn(Optional.of(user(3L, "ADMIN")));
        when(sellers.existsByUserId(3L)).thenReturn(true);
        assertEquals("ADMIN", service.loadAuthenticatedUser(3L).orElseThrow().role());
    }

    @Test
    void unknownUserGivesEmpty() {
        when(users.findById(4L)).thenReturn(Optional.empty());
        assertTrue(service.loadAuthenticatedUser(4L).isEmpty());
        verifyNoInteractions(sellers);
    }
}
