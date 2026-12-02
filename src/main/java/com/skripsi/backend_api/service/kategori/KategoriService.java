package com.skripsi.backend_api.service.kategori;

import com.skripsi.backend_api.config.KafkaTopicConfig;
import com.skripsi.backend_api.dto.kafka.KategoriDto;
import com.skripsi.backend_api.dto.kategori.request.KategoriReq;
import com.skripsi.backend_api.dto.kategori.response.KategoriRes;
import com.skripsi.backend_api.entity.Kategori;
import com.skripsi.backend_api.repository.KategoriRepository;
import com.skripsi.backend_api.service.kafka.KafkaOutboxService;
import com.skripsi.backend_api.utils.NormalizeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class KategoriService {
    
    private final KategoriRepository kategoriRepository;
    private final NormalizeUtil normalizeUtil;
    private final KafkaOutboxService kafkaService;

    private KategoriRes toResponse(Kategori k) {
        return KategoriRes.builder()
                .id(k.getId())
                .nama(k.getNama())
                .penanda(k.getPenanda())
                .keterangan(k.getKeterangan())
                .createdAt(k.getCreatedAt())
                .build();
    }

    public List<KategoriRes> findAll() {
        log.info("KategoriService.findAll - fetching all categories");
        List<KategoriRes> result = kategoriRepository.findAll().stream().map(this::toResponse).toList();
        log.info("KategoriService.findAll - total={}", result.size());
        return result;
    }

    public KategoriRes findById(Long id) {
        log.info("Start KategoriService.findById");
        Kategori k = kategoriRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Kategori not found"));
        log.info("KategoriService.findById - found nama={}", k.getNama());
        return toResponse(k);
    }

    @Transactional 
    public KategoriRes create(KategoriReq req) {
        String nama = normalizeUtil.normalizeText(req == null ? null : req.getNama());
        String penanda = normalizeUtil.normalizeText(req == null ? null : req.getPenanda());
        String keterangan = normalizeUtil.normalizeText(req == null ? null : req.getKeterangan());

        log.info("Start KategoriService.create - nama={}, penanda={}", nama, penanda);

        if (nama == null || nama.isBlank()) throw new IllegalArgumentException("Nama is required");
        if (penanda == null || penanda.isBlank()) throw new IllegalArgumentException("Penanda is required");
        if (kategoriRepository.existsByNama(nama)) throw new IllegalArgumentException("Nama already used");
        if (kategoriRepository.existsByPenanda(penanda)) throw new IllegalArgumentException("Penanda already used");

        Kategori k = Kategori.builder()
                .nama(nama)
                .penanda(penanda)
                .keterangan(keterangan)
                .build();

        Kategori saved = kategoriRepository.save(k);
        publishKategoriEvent(saved, "KATEGORI_CREATED");
        log.info("End KategoriService.create - created id={}, nama={}", saved.getId(), saved.getNama());
        return toResponse(saved);
    }

    @Transactional 
    public KategoriRes update(Long id, KategoriReq req) {
        String nama = normalizeUtil.normalizeText(req == null ? null : req.getNama());
        String penanda = normalizeUtil.normalizeText(req == null ? null : req.getPenanda());
        String keterangan = normalizeUtil.normalizeText(req == null ? null : req.getKeterangan());
        log.info("Start KategoriService.update - id={}, nama={}, penanda={}", id, nama, penanda);

        Kategori k = kategoriRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Kategori not found"));

        if (nama != null) {
            if (nama.isBlank()) throw new IllegalArgumentException("Nama cannot be blank");
            kategoriRepository.findByNama(nama).ifPresent(existing -> {
                if (!existing.getId().equals(k.getId())) throw new IllegalArgumentException("Nama already used");
            });
            k.setNama(nama);
        }

        if (penanda != null) {
            if (penanda.isBlank()) throw new IllegalArgumentException("Penanda cannot be blank");
            kategoriRepository.findByPenanda(penanda).ifPresent(existing -> {
                if (!existing.getId().equals(k.getId())) throw new IllegalArgumentException("Penanda already used");
            });
            k.setPenanda(penanda);
        }

        if (keterangan != null) k.setKeterangan(keterangan);

        Kategori saved = kategoriRepository.save(k);
        publishKategoriEvent(saved, "KATEGORI_UPDATED");
        log.info("End KategoriService.update - updated id={}, nama={}", saved.getId(), saved.getNama());
        return toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        log.info("Start KategoriService.delete - id={}", id);
        Kategori k = kategoriRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Kategori not found"));

        kategoriRepository.delete(k);
        publishKategoriEvent(k, "KATEGORI_DELETED");
        log.info("End KategoriService.delete - deleted id={}, nama={}", id, k.getNama());
    }

    // ─── Kafka Helper Method ─────────────────────────────────────────────────

    /**
     * Publish event Kategori ke topic TOPIC_KATEGORI (compacted).
     * Key Kafka = kategoriId
     */
    private void publishKategoriEvent(Kategori k, String eventType) {
        KategoriDto dto = new KategoriDto(
                k.getId(),
                k.getNama(),
                k.getPenanda()
        );

        kafkaService.append(
                KafkaTopicConfig.TOPIC_KATEGORI,
                "Kategori",
                k.getId(),
                eventType,
                1,
                dto
        );
    }
}
