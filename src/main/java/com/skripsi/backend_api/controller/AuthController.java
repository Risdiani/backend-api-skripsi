package com.skripsi.backend_api.controller;

import com.skripsi.backend_api.dto.BaseResponse;
import com.skripsi.backend_api.dto.user.request.LoginRequest;
import com.skripsi.backend_api.dto.user.request.UserRequest;
import com.skripsi.backend_api.dto.user.response.LoginResponse;
import com.skripsi.backend_api.dto.user.response.UserResponse;
import com.skripsi.backend_api.entity.User;
import com.skripsi.backend_api.repository.UserRepository;
import com.skripsi.backend_api.security.JwtService;
import com.skripsi.backend_api.security.TokenBlacklistService;
import com.skripsi.backend_api.service.user.UserService;
import com.skripsi.backend_api.security.UserDetailsServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import io.jsonwebtoken.ExpiredJwtException;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final TokenBlacklistService tokenBlacklistService;
    private final UserService userService;
    private final UserDetailsServiceImpl userDetailsService;

    @PostMapping("/login")
    public ResponseEntity<BaseResponse<Object>> login(@RequestBody LoginRequest req) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.getUsername(), req.getPassword())
        );

        String token = jwtService.generateToken(auth.getName());
        User u = userRepository.findByUsername(auth.getName()).orElseThrow();

        LoginResponse payload = LoginResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .userId(u.getId())
                .username(u.getUsername())
                .role(u.getRole() == null ? null : u.getRole().getName())
                .build();

        return ResponseEntity.ok(BaseResponse.ok(payload));
    }

    @PostMapping("/logout")
    public ResponseEntity<BaseResponse<Object>> logout(
            @RequestHeader(value = "Authorization", required = false) String authorization) {

        if (authorization == null || !authorization.startsWith("Bearer ")) {
            log.warn("AuthController.logout - gagal: header Authorization tidak ditemukan atau bukan Bearer");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(BaseResponse.unauthorized("Token tidak ditemukan", null));
        }

        String token = authorization.substring(7);
        try {
            String username = jwtService.extractUsername(token);
            String jti = jwtService.extractJti(token);
            tokenBlacklistService.revoke(jti, jwtService.extractExpiration(token));
            SecurityContextHolder.clearContext();

            log.info("AuthController.logout - berhasil logout username={}, jti={}", username, jti);
            return ResponseEntity.ok(BaseResponse.ok("Logout berhasil", (Object) null));
        } catch (ExpiredJwtException e) {
            // Token sudah expired memang tidak bisa dipakai lagi, bersihkan context & anggap logout sukses
            SecurityContextHolder.clearContext();
            log.info("AuthController.logout - token sudah expired, logout tetap diproses");
            return ResponseEntity.ok(BaseResponse.ok("Logout berhasil", (Object) null));
        } catch (Exception e) {
            log.warn("AuthController.logout - token tidak valid: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(BaseResponse.unauthorized("Token tidak valid", null));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<BaseResponse<Object>> register(@RequestBody UserRequest req) {
        UserResponse created = userService.create(req);
        return ResponseEntity.ok(BaseResponse.ok(created));
    }

    @GetMapping("/validate")
    public ResponseEntity<BaseResponse<Object>> validateToken(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            Authentication authentication) {

        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(BaseResponse.unauthorized("Token tidak ditemukan", null));
        }

        String username;

        // Jika sudah lolos & terautentikasi oleh JwtAuthFilter, langsung pakai username-nya
        if (authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            username = authentication.getName();
        } else {
            // Fallback validasi manual jika dipanggil tanpa melewati filter
            String token = authorization.substring(7);
            try {
                username = jwtService.extractUsername(token);
                String jti = jwtService.extractJti(token);

                if (tokenBlacklistService.isRevoked(jti)) {
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .body(BaseResponse.unauthorized("Token sudah tidak berlaku (logout)", null));
                }

                UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                if (!jwtService.validateToken(token, userDetails.getUsername())) {
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .body(BaseResponse.unauthorized("Token tidak valid atau kedaluwarsa", null));
                }
            } catch (DisabledException e) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(BaseResponse.unauthorized("Akun pengguna tidak aktif", null));
            } catch (Exception e) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(BaseResponse.unauthorized("Token tidak valid", null));
            }
        }

        UserResponse user = userService.findByUsername(username);
        return ResponseEntity.ok(BaseResponse.ok("Token valid", user));
    }
}