package com.skripsi.backend_api.utils;

import org.apache.poi.ss.usermodel.DateUtil;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.List;

public class DateConverter {
    public static final String ZONE_TIME_ID = "GMT+7";
    public static final ZoneId JAKARTA_ZONE = ZoneId.of("Asia/Jakarta");

    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("d-M-yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("M/d/yyyy"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("M/d/yy")
    );

    private static final List<DateTimeFormatter> DATE_TIME_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    );

    private DateConverter() {
    }

    public static OffsetDateTime nowOffsetDateTime() {
        return OffsetDateTime.now(JAKARTA_ZONE);
    }

    public static Date localDateTimeToDate(LocalDateTime startOfDay) {
        return Date.from(startOfDay.atZone(ZoneId.of(ZONE_TIME_ID)).toInstant());
    }

    public static LocalDateTime dateToLocalDateTime(Date date) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(date.getTime()), ZoneId.of(ZONE_TIME_ID));
    }

    public static LocalDateTime epochToLocalDateTime(Long epoch) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneId.of(ZONE_TIME_ID));
    }

    public static Date localDateToDate(LocalDate startOfDay) {
        return Date.from(startOfDay.atStartOfDay(ZoneId.of(ZONE_TIME_ID)).toInstant());
    }

    public static LocalDate dateToLocalDate(Date date) {
        return LocalDate.from(LocalDateTime.ofInstant(Instant.ofEpochMilli(date.getTime()), ZoneId.of(ZONE_TIME_ID)));
    }

    public static LocalDate epochToLocalDate(Long epoch) {
        return LocalDate.from(LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneId.of(ZONE_TIME_ID)));
    }

    public static Date zonedDateTimeToDate(ZonedDateTime startOfDay) {
        return Date.from(startOfDay.toInstant());
    }

    public static ZonedDateTime dateToZonedDateTime(Date date) {
        return ZonedDateTime.ofInstant(Instant.ofEpochMilli(date.getTime()), ZoneId.of(ZONE_TIME_ID));
    }

    public static ZonedDateTime epochToZonedDateTime(Long epoch) {
        return ZonedDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneId.of(ZONE_TIME_ID));
    }

    /**
     * Parse string tanggal (atau serial numerik Excel) menjadi LocalDate.
     * Jika value null/blank, mengembalikan defaultValue.
     */
    public static LocalDate parseLocalDate(String value, LocalDate defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String trimmed = value.trim();

        for (DateTimeFormatter dtf : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(trimmed, dtf);
            } catch (DateTimeParseException ignored) {
            }
        }

        if (trimmed.matches("\\d+(\\.\\d+)?")) {
            return DateUtil.getLocalDateTime(Double.parseDouble(trimmed)).toLocalDate();
        }

        throw new IllegalArgumentException("Format tanggal tidak dikenali: " + value);
    }

    /**
     * Parse string tanggal/waktu (atau serial numerik Excel) menjadi LocalDateTime.
     * Jika value hanya berisi tanggal, waktu diset ke awal hari (00:00:00).
     * Jika value null/blank, mengembalikan null.
     */
    public static LocalDateTime parseLocalDateTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();

        for (DateTimeFormatter dtf : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(trimmed, dtf).atStartOfDay();
            } catch (DateTimeParseException ignored) {
            }
        }

        for (DateTimeFormatter dtf : DATE_TIME_FORMATTERS) {
            try {
                return LocalDateTime.parse(trimmed, dtf);
            } catch (DateTimeParseException ignored) {
            }
        }

        if (trimmed.matches("\\d+(\\.\\d+)?")) {
            return DateUtil.getLocalDateTime(Double.parseDouble(trimmed));
        }

        throw new IllegalArgumentException(
                "Format tanggal tidak dikenali: " + value + " (gunakan DD-MM-YYYY)");
    }
}