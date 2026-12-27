package com.payflow.user.controller;

import com.payflow.user.dto.JwtAuthResponse;
import com.payflow.user.dto.LoginDto;
import com.payflow.user.dto.RegisterDto;
import com.payflow.user.dto.UserResponse;
import com.payflow.user.model.Role;
import com.payflow.user.model.User;
import com.payflow.user.repository.UserRepository;
import com.payflow.user.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserAuthTests {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRegisterUserWithBcryptEncodedPassword() {
        AuthController authController = new AuthController(authenticationManager, userRepository, passwordEncoder, jwtTokenProvider);
        RegisterDto dto = new RegisterDto();
        dto.setUsername("alice");
        dto.setEmail("alice@example.com");
        dto.setPassword("PlainSecret123!");
        dto.setRole(Role.ROLE_CUSTOMER);

        when(userRepository.findByUsername("alice")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());

        ResponseEntity<String> response = authController.register(dto);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertNotEquals("PlainSecret123!", captor.getValue().getPassword());
        assertTrue(passwordEncoder.matches("PlainSecret123!", captor.getValue().getPassword()));
    }

    @Test
    void shouldLoginAndReturnJwtToken() {
        AuthController authController = new AuthController(authenticationManager, userRepository, passwordEncoder, jwtTokenProvider);
        LoginDto dto = new LoginDto();
        dto.setUsername("alice");
        dto.setPassword("PlainSecret123!");

        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);
        when(jwtTokenProvider.generateToken(auth)).thenReturn("mock-jwt-token");

        ResponseEntity<JwtAuthResponse> response = authController.login(dto);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("mock-jwt-token", response.getBody().getAccessToken());
    }

    @Test
    void shouldReturnUserResponseWithoutPasswordOnMeEndpoint() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .username("alice")
                .email("alice@example.com")
                .password("$2a$10$hashedPasswordShouldNotLeak")
                .role(Role.ROLE_CUSTOMER)
                .build();

        Authentication auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);

        UserController userController = new UserController();
        ResponseEntity<UserResponse> response = userController.getCurrentUser();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("alice", response.getBody().getUsername());
        assertEquals("alice@example.com", response.getBody().getEmail());
        assertEquals(Role.ROLE_CUSTOMER, response.getBody().getRole());
    }
}
