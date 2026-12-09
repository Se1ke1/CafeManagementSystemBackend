package com.example.cafemanagementsystem.domains.menu.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Slf4j
@Service
public class CatalogImageCleanup {
    private static final int PAGE_SIZE = 250;

    private final CatalogImageConfiguration.Settings settings;
    private final CatalogImageKeys keys;
    private final CatalogImageLifecycle lifecycle;
    private final ObjectProvider<S3Client> client;
    private final Clock clock;
    private final Duration grace;
    private final boolean enabled;

    CatalogImageCleanup(CatalogImageConfiguration.Settings settings, CatalogImageKeys keys,
                        CatalogImageLifecycle lifecycle, ObjectProvider<S3Client> client, Clock clock,
                        @Value("${cafe.image.cleanup.grace}") Duration grace,
                        @Value("${cafe.image.cleanup.enabled}") boolean enabled) {
        if (grace.isNegative() || grace.isZero()) {
            throw new IllegalArgumentException("Catalog image cleanup grace must be positive");
        }
        this.settings = settings;
        this.keys = keys;
        this.lifecycle = lifecycle;
        this.client = client;
        this.clock = clock;
        this.grace = grace;
        this.enabled = enabled;
    }

    @Scheduled(initialDelayString = "${cafe.image.cleanup.interval}", fixedDelayString = "${cafe.image.cleanup.interval}")
    public void scheduledSweep() {
        if (enabled) sweep(clock.instant());
    }

    public void sweep(Instant now) {
        if (!keys.canSweep()) {
            if (!settings.bucket().isBlank()) {
                log.warn("Skipping catalog image cleanup: check the image URL and database-specific prefix ({})", settings.prefix());
            }
            return;
        }

        S3Client s3 = client.getObject();
        String token = null;
        int inspected = 0;
        int deleted = 0;
        int failed = 0;
        do {
            var request = ListObjectsV2Request.builder().bucket(settings.bucket()).prefix(settings.prefix() + "/")
                    .delimiter("/").maxKeys(PAGE_SIZE).continuationToken(token).build();
            var page = s3.listObjectsV2(request);
            for (var object : page.contents()) {
                String key = object.key();
                if (!keys.ownsKey(key)) continue;
                inspected++;
                try {
                    // The claim commits before this call; a failed or ambiguous DELETE is safe to retry.
                    if (lifecycle.claimIfDue(key, now, grace)) {
                        s3.deleteObject(DeleteObjectRequest.builder().bucket(settings.bucket()).key(key).build());
                        deleted++;
                    }
                } catch (RuntimeException failure) {
                    failed++;
                    log.warn("Catalog image cleanup will retry {}", key, failure);
                }
            }
            String next = page.nextContinuationToken();
            if (!Boolean.TRUE.equals(page.isTruncated())) break;
            if (next == null || next.isBlank() || next.equals(token)) {
                throw new IllegalStateException("S3 returned a truncated catalog image page without a new continuation token");
            }
            token = next;
        } while (true);
        log.info("Catalog image cleanup for {}: inspected={}, deleted={}, failed={}", settings.prefix(), inspected, deleted, failed);
    }
}
