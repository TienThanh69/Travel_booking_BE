package com.example.smart_booking_system.service;

import com.example.smart_booking_system.dto.request.auth.LoginRequest;
import com.example.smart_booking_system.dto.response.auth.LoginResponse;
import com.example.smart_booking_system.entity.User;
import com.example.smart_booking_system.exception.UnauthorizedException;
import com.example.smart_booking_system.repository.UserRepository;
import com.example.smart_booking_system.security.CustomUserDetails;
import com.example.smart_booking_system.security.JwtTokenProvider;
import com.example.smart_booking_system.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {
    @Mock
    private UserRepository userRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtTokenProvider tokenProvider;

    @InjectMocks
    private AuthServiceImpl authService; // Giả định tên class triển khai là AuthServiceImpl

    private LoginRequest loginRequest;
    private User mockUser;

    @BeforeEach
    void setUp() {
        loginRequest = new LoginRequest();
        loginRequest.setEmail("test@example.com");
        loginRequest.setPassword("password123");

        mockUser = new User();
        mockUser.setUserId("user-123");
        mockUser.setFullName("Thang");
        mockUser.setEmail("test@example.com");
        mockUser.setIsEmailVerified(true);
        mockUser.setStatus("ACTIVE");
    }

    // 1. Test trường hợp Email không tồn tại
    @Test
    void login_ShouldThrowUnauthorized_WhenEmailNotFound() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());

        UnauthorizedException exception = assertThrows(UnauthorizedException.class, () -> authService.login(loginRequest));
        assertEquals("Email hoặc mật khẩu không chính xác", exception.getMessage());
    }

    // 2. Test trường hợp chưa xác thực Email (403 Logic)
    @Test
    void login_ShouldThrowDisabledException_WhenEmailNotVerified() {
        mockUser.setIsEmailVerified(false);
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(mockUser));

        DisabledException exception = assertThrows(DisabledException.class, () -> authService.login(loginRequest));
        assertEquals("Tài khoản chưa được xác thực. Vui lòng kiểm tra email!", exception.getMessage());
    }

    // 3. Test trường hợp tài khoản bị khóa (BANNED/SUSPENDED)
    @Test
    void login_ShouldThrowLockedException_WhenUserIsBanned() {
        mockUser.setStatus("BANNED");
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(mockUser));

        LockedException exception = assertThrows(LockedException.class, () -> authService.login(loginRequest));
        assertEquals("Tài khoản của bạn đã bị khóa: " + mockUser.getStatus(), exception.getMessage());
    }

    // 4. Test trường hợp sai mật khẩu (AuthenticationManager ném lỗi)
    @Test
    void login_ShouldThrowException_WhenPasswordIsIncorrect() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(mockUser));
        // Giả lập AuthenticationManager ném lỗi mặc định của Spring Security
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Invalid credentials"));

        assertThrows(BadCredentialsException.class, () -> authService.login(loginRequest));
    }

    // 5. Test trường hợp Đăng nhập thành công
    @Test
    void login_ShouldReturnLoginResponse_WhenSuccess() {
        // GIVEN
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(mockUser));

        // Mock Authentication object
        Authentication auth = mock(Authentication.class);
        CustomUserDetails userDetails = mock(CustomUserDetails.class);

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(auth.getPrincipal()).thenReturn(userDetails);
        when(userDetails.getAuthorities()).thenReturn(Collections.emptySet());

        when(tokenProvider.generateToken(auth)).thenReturn("mock-jwt-token");
        when(tokenProvider.getExpirationTime()).thenReturn(3600L);

        // WHEN
        LoginResponse response = authService.login(loginRequest);

        // THEN
        assertNotNull(response);
        assertEquals("mock-jwt-token", response.getAccessToken());
        assertEquals("test@example.com", response.getUser().getEmail());
        assertEquals("Thang", response.getUser().getFullName());
        assertEquals("ACTIVE", response.getUser().getStatus());
    }
}
