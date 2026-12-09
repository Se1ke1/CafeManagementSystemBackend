package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;

record CatalogImage(String contentType, String extension, byte[] bytes) {
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_PIXELS = 16_000_000;

    static CatalogImage read(MultipartFile file) {
        if (file.isEmpty()) throw new BaseException(INVALID_CATALOG_IMAGE);
        if (file.getSize() > MAX_BYTES) throw new BaseException(CATALOG_IMAGE_TOO_LARGE);
        try {
            byte[] bytes = file.getBytes();
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw new BaseException(UNSUPPORTED_CATALOG_IMAGE);
                var reader = readers.next();
                try {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    if (!completeContainer(format, bytes)) throw new BaseException(INVALID_CATALOG_IMAGE);
                    reader.setInput(input, true, true);
                    long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                    if (pixels > MAX_PIXELS) throw new BaseException(CATALOG_IMAGE_TOO_LARGE);
                    reader.read(0).flush();
                    return new CatalogImage("image/" + format, format.equals("jpeg") ? "jpg" : format, bytes);
                } finally {
                    reader.dispose();
                }
            }
        } catch (BaseException failure) {
            throw failure;
        } catch (IOException | RuntimeException failure) {
            throw new BaseException(INVALID_CATALOG_IMAGE, failure);
        }
    }

    // Some image readers return partial pixels even if the end of a file is missing.
    private static boolean completeContainer(String format, byte[] bytes) {
        int end = bytes.length;
        var data = ByteBuffer.wrap(bytes);
        return switch (format) {
            case "jpeg" -> end >= 4 && data.getShort(end - 2) == (short) 0xffd9;
            case "png" -> end >= 12 && data.getInt(end - 12) == 0 && data.getInt(end - 8) == 0x49454e44
                    && data.getInt(end - 4) == 0xae426082; // Zero-length IEND chunk and its CRC.
            case "webp" -> end >= 12 && Integer.toUnsignedLong(data.order(ByteOrder.LITTLE_ENDIAN).getInt(4)) == end - 8;
            default -> throw new BaseException(UNSUPPORTED_CATALOG_IMAGE);
        };
    }
}
