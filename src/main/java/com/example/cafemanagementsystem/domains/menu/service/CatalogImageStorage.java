package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.Clock;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.IMAGE_STORAGE_UNAVAILABLE;

@Service
@RequiredArgsConstructor
public class CatalogImageStorage {
    private final CatalogImageKeys keys;
    private final CatalogImageLifecycle lifecycle;
    private final Clock clock;
    private final ObjectProvider<S3Client> client;

    public String upload(MultipartFile file) {
        CatalogImage image = CatalogImage.read(file);
        try {
            String key = keys.newKey(image.extension());
            String url = keys.urlForKey(key);
            var put = PutObjectRequest.builder().bucket(keys.bucket()).key(key)
                    .contentType(image.contentType()).cacheControl("public, max-age=31536000, immutable").build();
            // Record this database's ownership before a PUT whose network response can be lost.
            lifecycle.reserveUpload(key);
            client.getObject().putObject(put, RequestBody.fromBytes(image.bytes()));
            lifecycle.uploaded(key, clock.instant());
            return url;
        } catch (RuntimeException failure) {
            throw new BaseException(IMAGE_STORAGE_UNAVAILABLE, failure);
        }
    }
}
