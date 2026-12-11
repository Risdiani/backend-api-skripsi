package com.skripsi.backend_api.utils;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ExcelUtil {

    private ExcelUtil() {
    }

    /**
     * Membaca baris header Excel dan menormalisasi key menjadi lowercase + underscore.
     * Contoh: "Kode Produk" -> "kode_produk".
     */
    public static Map<String, Integer> extractHeaders(Row headerRow, DataFormatter formatter) {
        if (headerRow == null) {
            throw new IllegalArgumentException("Header row is missing");
        }
        Map<String, Integer> headers = new HashMap<>();
        for (Cell cell : headerRow) {
            String key = formatter.formatCellValue(cell)
                    .trim()
                    .toLowerCase()
                    .replaceAll("\\s+", "_");
            if (!key.isBlank()) {
                headers.put(key, cell.getColumnIndex());
            }
        }
        return headers;
    }

    /**
     * Memastikan semua kolom wajib tersedia pada header Excel.
     */
    public static void validateRequiredHeaders(Map<String, Integer> headers, List<String> requiredColumns) {
        List<String> missing = requiredColumns.stream()
                .filter(h -> !headers.containsKey(h.toLowerCase()))
                .toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Kolom wajib tidak ditemukan: " + String.join(", ", missing));
        }
    }

    /**
     * Mengembalikan true jika semua sel pada baris kosong/spasi saja.
     */
    public static boolean isRowEmpty(Row row, DataFormatter formatter) {
        if (row == null) {
            return true;
        }
        for (Cell cell : row) {
            if (cell != null && !formatter.formatCellValue(cell).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Mengambil nilai teks (trimmed) dari sel berdasarkan nama kolom header.
     */
    public static String getCellValue(Row row, Map<String, Integer> headers,
                                      DataFormatter formatter, String field) {
        Integer idx = headers.get(field.trim().toLowerCase());
        if (idx == null) {
            return null;
        }
        Cell cell = row.getCell(idx, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        return cell == null ? null : formatter.formatCellValue(cell).trim();
    }
}