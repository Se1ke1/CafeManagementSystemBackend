package com.example.cafemanagementsystem.domains.menu.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;
import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CatalogImageConfiguration.Settings.class)
class CatalogImageConfiguration {
    @Bean
    Clock catalogImageClock() { return Clock.systemUTC(); }

    @ConfigurationProperties("cafe.image")
    record Settings(String bucket, String region, String awsProfile, String publicBaseUrl, String prefix,
                    String endpoint, boolean pathStyle) {}

    @Bean
    @Lazy
    S3Client catalogImageClient(Settings settings) {
        var builder = S3Client.builder().region(Region.of(settings.region()));
        if (!settings.awsProfile().isBlank()) {
            builder.credentialsProvider(ProfileCredentialsProvider.create(settings.awsProfile()));
        }
        if (!settings.endpoint().isBlank()) {
            builder.endpointOverride(URI.create(settings.endpoint()));
            // Local S3-compatible endpoints can require a fixed-length PUT.
            builder.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(settings.pathStyle())
                            .chunkedEncodingEnabled(false).build());
        } else {
            builder.forcePathStyle(settings.pathStyle());
        }
        return builder.build();
    }
}
