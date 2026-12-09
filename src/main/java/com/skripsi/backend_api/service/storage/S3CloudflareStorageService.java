package com.skripsi.backend_api.service.storage;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.skripsi.backend_api.dto.user.response.UserResponse;
import com.skripsi.backend_api.entity.User;
import com.skripsi.backend_api.repository.UserRepository;
import com.skripsi.backend_api.utils.AuthContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Slf4j
@Service
@RequiredArgsConstructor
public class S3CloudflareStorageService {

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;

    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );

    private final S3Client s3Client;
    private final UserRepository userRepository;
    private final AuthContext authContext;

    @Value("${cloudflare.r2.bucket-name}")
    private String bucketName;

    @Value("${cloudflare.r2.public-url}")
    private String publicUrl;

    /**
     * Upload foto profil user yang sedang login, perbarui kolom photo di DB,
     * dan bersihkan foto lama (atau rollback foto baru jika gagal simpan ke DB).
     */
    public UserResponse uploadProfilePhoto(MultipartFile file) {
        String username = authContext.getCurrentUsername();
        if (username == null) {
            log.warn("S3CloudflareStorageService.uploadProfilePhoto - user belum terautentikasi");
            throw new IllegalArgumentException("User belum terautentikasi");
        }

        log.info("S3CloudflareStorageService.uploadProfilePhoto - start username={}", username);

        User user = userRepository.findWithRoleByUsername(username)
                .orElseThrow(() -> {
                    log.warn("S3CloudflareStorageService.uploadProfilePhoto - user tidak ditemukan username={}", username);
                    return new IllegalArgumentException("User not found");
                });

        String folder = "profile/" + user.getId();
        String oldObjectKey = user.getPhoto();
        String newObjectKey = null;

        try {
            newObjectKey = uploadFile(file, folder);

            user.setPhoto(newObjectKey);
            User savedUser = userRepository.save(user);

            // Hapus foto lama setelah database berhasil diperbarui
            if (oldObjectKey != null
                    && !oldObjectKey.isBlank()
                    && !oldObjectKey.equals(newObjectKey)) {
                deleteQuietly(oldObjectKey, "foto profil lama");
            }

            log.info("S3CloudflareStorageService.uploadProfilePhoto - success username={}, objectKey={}",
                    username, newObjectKey);
            return toUserResponse(savedUser);

        } catch (IllegalArgumentException e) {
            // Validasi input/file gagal -> rollback jika sudah sempat upload, lalu lempar 400
            if (newObjectKey != null) {
                deleteQuietly(newObjectKey, "rollback foto profil baru");
            }
            log.warn("S3CloudflareStorageService.uploadProfilePhoto - validasi gagal username={}: {}",
                    username, e.getMessage());
            throw e;

        } catch (Exception e) {
            // Error I/O, S3, atau DB -> rollback file baru agar tidak jadi orphan object di R2
            if (newObjectKey != null) {
                deleteQuietly(newObjectKey, "rollback foto profil baru");
            }
            log.error("S3CloudflareStorageService.uploadProfilePhoto - gagal username={}", username, e);
            throw new RuntimeException("Gagal memperbarui foto profil", e);
        }
    }

    public String uploadFile(MultipartFile file, String folder) throws IOException {
        validateFile(file);

        if (folder == null || !folder.matches("^[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*$")) {
            throw new IllegalArgumentException("Folder tidak valid");
        }

        String contentType = file.getContentType();
        String extension = ALLOWED_TYPES.get(contentType);
        String objectKey = folder + "/" + UUID.randomUUID() + extension;

        byte[] fileBytes = file.getBytes();

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .contentType(contentType)
                .contentLength((long) fileBytes.length)
                .build();

        s3Client.putObject(request, RequestBody.fromBytes(fileBytes));
        log.debug("S3CloudflareStorageService.uploadFile - uploaded objectKey={}, size={}",
                objectKey, fileBytes.length);

        return objectKey;
    }

    public void deleteFile(String objectKey) {
        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .build();

        s3Client.deleteObject(request);
        log.debug("S3CloudflareStorageService.deleteFile - deleted objectKey={}", objectKey);
    }

    public String getPublicUrl(String objectKey) {
        String encodedKey = Arrays.stream(objectKey.split("/"))
                .map(segment -> URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(Collectors.joining("/"));

        return publicUrl.replaceAll("/+$", "") + "/" + encodedKey;
    }

    // ─── Helper Methods ──────────────────────────────────────────────────────

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File tidak boleh kosong");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Ukuran file maksimal 5 MB");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.containsKey(contentType)) {
            throw new IllegalArgumentException("Format file harus JPEG, PNG, atau WebP");
        }
    }

    private void deleteQuietly(String objectKey, String context) {
        try {
            deleteFile(objectKey);
        } catch (Exception e) {
            log.error("Gagal menghapus {} di R2: objectKey={}", context, objectKey, e);
        }
    }

    private UserResponse toUserResponse(User u) {
        return UserResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .email(u.getEmail())
                .fullName(u.getFullName())
                .phone(u.getPhone())
                .photo(u.getPhoto() == null || u.getPhoto().isBlank() ? null : getPublicUrl(u.getPhoto()))
                .role(u.getRole() == null ? null : u.getRole().getName())
                .isActive(u.getIsActive())
                .build();
    }
}