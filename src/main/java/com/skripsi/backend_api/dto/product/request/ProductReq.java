package com.skripsi.backend_api.dto.product.request;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductReq {
    private String kodeProduk;
    private String namaProduk;
    private Long kategoriId;
    private String satuan;
    private BigDecimal harga;
    private Integer stokTersedia;
    private Boolean isActive;
    private LocalDateTime tanggalKadaluarsa;
}