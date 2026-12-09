package com.skripsi.backend_api.controller;

import com.skripsi.backend_api.dto.BaseResponse;
import com.skripsi.backend_api.dto.user.response.UserResponse;
import com.skripsi.backend_api.service.storage.S3CloudflareStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/storage")
@RequiredArgsConstructor
public class StorageS3Controller {

    private final S3CloudflareStorageService storageService;

    @PostMapping(
            value = "/upload/profile",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<BaseResponse<Object>> uploadProfilePhoto(
            @RequestParam("file") MultipartFile file) {
        UserResponse updatedUser = storageService.uploadProfilePhoto(file);
        return ResponseEntity.ok(
                BaseResponse.ok("Foto profil berhasil diperbarui", updatedUser)
        );
    }
}
