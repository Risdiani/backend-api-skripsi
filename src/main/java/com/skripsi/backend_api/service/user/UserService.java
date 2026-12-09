package com.skripsi.backend_api.service.user;

import com.skripsi.backend_api.config.KafkaTopicConfig;
import com.skripsi.backend_api.dto.kafka.UserDto;
import com.skripsi.backend_api.dto.user.request.UserRequest;
import com.skripsi.backend_api.dto.user.response.UserResponse;
import com.skripsi.backend_api.entity.Role;
import com.skripsi.backend_api.entity.User;
import com.skripsi.backend_api.repository.RoleRepository;
import com.skripsi.backend_api.repository.UserRepository;
import com.skripsi.backend_api.service.kafka.KafkaOutboxService;
import com.skripsi.backend_api.service.storage.S3CloudflareStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final KafkaOutboxService kafkaService;
    private final S3CloudflareStorageService storageService;

    private UserResponse toResponse(User u) {
        return UserResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .email(u.getEmail())
                .fullName(u.getFullName())
                .phone(u.getPhone())
                .photo(u.getPhoto() == null || u.getPhoto().isBlank() ? null : storageService.getPublicUrl(u.getPhoto()))   
                .role(u.getRole() == null ? null : u.getRole().getName())
                .isActive(u.getIsActive())
                .build();
    }

    public List<UserResponse> findAll() {
        log.info("UserService.findAll - fetching all users");
        List<UserResponse> result = userRepository.findAll().stream().map(this::toResponse).toList();
        log.info("UserService.findAll - total={}", result.size());
        return result;
    }

    public UserResponse findById(Long id) {
        log.info("UserService.findById - id={}", id);
        User u = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        log.info("UserService.findById - found username={}", u.getUsername());
        return toResponse(u);
    }

    @Transactional(readOnly = true)
    public UserResponse findByUsername(String username) {
        log.info("UserService.findByUsername - username={}", username);
        User u = userRepository.findWithRoleByUsername(username)
                .orElseThrow(() -> {
                    log.warn("UserService.findByUsername - user not found: {}", username);
                    return new IllegalArgumentException("User not found");
                });
        return toResponse(u);
    }

    @Transactional 
    public UserResponse create(UserRequest req) {
        log.info("UserService.create - username={}, email={}, roleId={}, isActive={}",
                req.getUsername(), req.getEmail(), req.getRoleId(), req.getIsActive());

        if (userRepository.existsByUsername(req.getUsername())) {
            log.warn("UserService.create - username already used: {}", req.getUsername());
            throw new IllegalArgumentException("Username already used");
        }
        if (userRepository.existsByEmail(req.getEmail())) {
            log.warn("UserService.create - email already used: {}", req.getEmail());
            throw new IllegalArgumentException("Email already used");
        }
        if (req.getPassword() == null || req.getPassword().isBlank()) {
            log.warn("UserService.create - password is missing for username={}", req.getUsername());
            throw new IllegalArgumentException("Password is required");
        }
        if (req.getRoleId() == null) {
            log.warn("UserService.create - roleId is missing for username={}", req.getUsername());
            throw new IllegalArgumentException("roleId is required");
        }

        Role role = roleRepository.findById(req.getRoleId())
                .orElseThrow(() -> new IllegalArgumentException("Role not found"));

        User u = User.builder()
                .username(req.getUsername())
                .password(passwordEncoder.encode(req.getPassword())) // jangan pernah log password
                .email(req.getEmail())
                .fullName(req.getFullName())
                .phone(req.getPhone())
                .role(role)
                .isActive(req.getIsActive() == null ? true : req.getIsActive())
                .build();

        User saved = userRepository.save(u);
        publishUserEvent(toKafkaDto(saved), "USER_CREATED");
        log.info("UserService.create - created id={}, username={}", saved.getId(), saved.getUsername());
        return toResponse(saved);
    }

    @Transactional 
    public UserResponse update(Long id, UserRequest req) {
        log.info("UserService.update - id={}, username={}, email={}, roleId={}, isActive={}",
                id, req.getUsername(), req.getEmail(), req.getRoleId(), req.getIsActive());

        User u = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (req.getEmail() != null && !req.getEmail().equals(u.getEmail())
                && userRepository.existsByEmail(req.getEmail())) {
            log.warn("UserService.update - email already used: {}", req.getEmail());
            throw new IllegalArgumentException("Email already used");
        }

        if (req.getUsername() != null) u.setUsername(req.getUsername());
        if (req.getEmail() != null) u.setEmail(req.getEmail());
        if (req.getFullName() != null) u.setFullName(req.getFullName());
        if (req.getPhone() != null) u.setPhone(req.getPhone());
        if (req.getIsActive() != null) u.setIsActive(req.getIsActive());

        if (req.getRoleId() != null) {
            Role role = roleRepository.findById(req.getRoleId())
                    .orElseThrow(() -> new IllegalArgumentException("Role not found"));
            u.setRole(role);
        }

        if (req.getPassword() != null && !req.getPassword().isBlank()) {
            u.setPassword(passwordEncoder.encode(req.getPassword()));
        }

        User saved = userRepository.save(u);
        publishUserEvent(toKafkaDto(saved), "USER_UPDATED");
        log.info("UserService.update - updated id={}, username={}", saved.getId(), saved.getUsername());
        return toResponse(saved);
    }

    @Transactional 
    public void delete(Long id) {
        log.info("UserService.delete - id={}", id);
        User u = userRepository.findById(id)
                .orElseThrow(() -> {
                    log.warn("UserService.delete - user not found id={}", id);
                    return new IllegalArgumentException("User not found");
                });
        // Bangun DTO sebelum delete agar relasi role (LAZY) terbaca dengan aman
        UserDto dto = toKafkaDto(u);
        String username = u.getUsername();
        userRepository.delete(u);
        publishUserEvent(dto, "USER_DELETED");
        log.info("UserService.delete - deleted id={}, username={}", id, username);
    }

    @Transactional
    public String updatePhotoByUsername(String username, String newObjectKey) {
        User user = userRepository.findWithRoleByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String oldObjectKey = user.getPhoto();

        user.setPhoto(newObjectKey);
        userRepository.save(user);

        log.info("UserService.updatePhotoByUsername - photo updated for username={}", username);

        return oldObjectKey;
    }

    // ─── Kafka Helper Methods ────────────────────────────────────────────────
    private UserDto toKafkaDto(User u) {
        return new UserDto(
                u.getId(),
                u.getFullName(),
                u.getRole() != null ? u.getRole().getName() : null,
                u.getIsActive()
        );
    }
    /**
     * Publish event User ke topic TOPIC_USER (compacted).
     * Key Kafka = userId
     */
    private void publishUserEvent(UserDto dto, String eventType) {
        kafkaService.append(
                KafkaTopicConfig.TOPIC_USER,
                "User",
                dto.getUserId(),
                eventType,
                1,
                dto
        );
        log.info("UserService - published Kafka event={} userId={}", eventType, dto.getUserId());
    }
}