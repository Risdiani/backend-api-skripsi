package com.skripsi.backend_api.utils;

import java.math.BigDecimal;

public class BaseUtil {

    private BaseUtil() {
    }

    public static Long parseLong(String value) {
        return parseLong(value, null);
    }

    public static Long parseLong(String value, Long defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            String cleaned = value.replaceAll("[^0-9-]", "");
            return cleaned.isBlank() ? defaultValue : Long.parseLong(cleaned);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static Integer parseInteger(String value, Integer defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            String cleaned = value.replaceAll("[^0-9-]", "");
            return cleaned.isBlank() ? defaultValue : Integer.parseInt(cleaned);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static BigDecimal parseBigDecimal(String value, BigDecimal defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            // Hapus karakter non-numerik kecuali titik, koma, dan minus
            String cleaned = value.replaceAll("[^0-9.,\\-]", "").replace(",", "");
            return cleaned.isBlank() ? defaultValue : new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static Boolean parseBoolean(String value, Boolean defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String v = value.trim().toLowerCase();
        return v.equals("1") || v.equals("true") || v.equals("yes") || v.equals("ya");
    }
}