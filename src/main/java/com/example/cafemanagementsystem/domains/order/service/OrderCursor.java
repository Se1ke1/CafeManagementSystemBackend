package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

record OrderCursor(Timestamp time, UUID id) {
    static String encode(Instant time, UUID id) {
        return time + "_" + id;
    }

    static OrderCursor parse(String value, BaseExceptionStatus invalid) {
        if (value == null) return new OrderCursor(null, null);
        int separator = value.indexOf('_');
        if (value.length() > 72 || separator < 4 || value.charAt(4) != '-') throw new BaseException(invalid);
        UUID id = BaseEntity.parseId(value.substring(separator + 1)).orElseThrow(() -> new BaseException(invalid));
        try {
            return new OrderCursor(Timestamp.from(Instant.parse(value.substring(0, separator))), id);
        } catch (DateTimeParseException ex) {
            throw new BaseException(invalid);
        }
    }
}
