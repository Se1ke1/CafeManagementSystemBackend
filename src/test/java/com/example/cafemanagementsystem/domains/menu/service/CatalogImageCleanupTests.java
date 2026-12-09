package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload.MenuDetail;
import com.example.cafemanagementsystem.domains.menu.payload.MenuWrite;
import com.example.cafemanagementsystem.domains.menu.repository.CategoryRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.CATALOG_IMAGE_EXPIRED;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ActiveProfiles("local")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:catalog-image-cleanup;MODE=MySQL;NON_KEYWORDS=USER",
        "cafe.image.bucket=cleanup-test", "cafe.image.public-base-url=https://images.example.test",
        "cafe.image.prefix=catalog/local/gc-tests", "cafe.image.cleanup.enabled=false",
        "cafe.image.cleanup.grace=7d"})
class CatalogImageCleanupTests {
    private static final String BUCKET = "cleanup-test";
    private static final String PREFIX = "catalog/local/gc-tests/";
    private static final Duration GRACE = Duration.ofDays(7);

    @Autowired CatalogImageStorage storage;
    @Autowired AdminMenuService menus;
    @Autowired CatalogImageCleanup cleanup;
    @Autowired CategoryRepository categories;
    @Autowired MenuItemRepository items;
    @Autowired TransactionTemplate transactions;
    @MockitoBean S3Client s3;
    @MockitoBean Clock clock;

    private final Map<String, Instant> objects = new ConcurrentSkipListMap<>();
    private Instant now = Instant.parse("2026-12-01T00:00:00Z");
    private UUID category;
    private byte[] png;
    private int pageSize = 250;

    @BeforeEach
    void setUp() throws Exception {
        category = categories.save(Category.builder().categoryName("정리 검증").build()).getId();
        when(clock.instant()).thenAnswer(call -> now);
        when(clock.millis()).thenAnswer(call -> now.toEpochMilli());
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", bytes);
        png = bytes.toByteArray();
        when(s3.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenAnswer(call -> {
            PutObjectRequest request = call.getArgument(0);
            assertThat(request.bucket()).isEqualTo(BUCKET);
            objects.put(request.key(), now);
            return PutObjectResponse.builder().build();
        });
        when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenAnswer(call -> list(call.getArgument(0)));
        when(s3.deleteObject(any(DeleteObjectRequest.class))).thenAnswer(call -> delete(call.getArgument(0)));
    }

    @Test
    void deletesOnlyTheReplacedAndAbandonedImagesAfterTheirFullGracePeriod() {
        String old = upload(), group = upload(), choice = upload();
        var menu = save(null, old, group, choice);
        sweep();
        now = now.plus(Duration.ofDays(60));
        String replacement = upload(), abandoned = upload();
        save(menu, replacement, group, choice);
        sweep();
        now = now.plus(GRACE).minusSeconds(1);
        sweep();
        assertThat(objects.keySet()).containsExactlyInAnyOrder(key(old), key(abandoned), key(replacement), key(group), key(choice));

        now = now.plusSeconds(2);
        sweep();
        assertThat(objects.keySet()).containsExactlyInAnyOrder(key(replacement), key(group), key(choice));
        var saved = menus.detail(menu.id());
        assertThat(saved.imageUrl()).isEqualTo(replacement);
        assertThat(saved.optionGroups().get(0).imageUrl()).isEqualTo(group);
        assertThat(saved.optionGroups().get(0).items().get(0).imageUrl()).isEqualTo(choice);
    }

    @Test
    void oneRemainingReferenceOrReattachmentProtectsTheImageAndRestartsGrace() {
        String shared = upload();
        var menu = save(null, shared, shared, shared);
        save(menu, null, null, shared);
        now = now.plus(GRACE.multipliedBy(3));
        sweep();
        assertThat(objects).containsKey(key(shared));

        save(menu, null, null, null);
        sweep();
        now = now.plus(GRACE).minusSeconds(1);
        var other = save(null, null, shared, null);
        now = now.plus(GRACE);
        sweep();
        assertThat(objects).containsKey(key(shared));
        save(other, null, null, null);
        sweep();
        now = now.plus(GRACE).minusSeconds(1);
        sweep();
        assertThat(objects).containsKey(key(shared));
        now = now.plusSeconds(2);
        sweep();
        assertThat(objects).doesNotContainKey(key(shared));
    }

    @Test
    void discoversOlderUploadsAcrossPagesAndIgnoresOtherOwnersAndUnmanagedFiles() {
        pageSize = 1;
        String legacy = PREFIX + UUID.randomUUID() + ".png";
        String attached = PREFIX + UUID.randomUUID() + ".webp";
        String nested = PREFIX + "nested/" + UUID.randomUUID() + ".jpg";
        String other = "catalog/local/another-db/" + UUID.randomUUID() + ".png";
        String manual = PREFIX + "banner.png";
        for (String key : List.of(legacy, attached, nested, other, manual)) {
            objects.put(key, now.minus(Duration.ofDays(100)));
        }
        // Direct insert models a catalog row saved before lifecycle tracking was introduced.
        items.save(MenuItem.builder().category(categories.getReferenceById(category)).name("기존 메뉴")
                .status(MenuStatus.HIDDEN).imageUrl("https://images.example.test/" + attached).build());
        sweep();
        now = now.plus(GRACE).minusSeconds(1);
        sweep();
        assertThat(objects).hasSize(5);
        now = now.plusSeconds(2);
        sweep();
        assertThat(objects.keySet()).containsExactlyInAnyOrder(attached, nested, other, manual);
    }

    @Test
    void preservesOldCdnLinksUntilTheirLastReferenceIsRemoved() {
        String url = upload();
        String objectKey = key(url);
        String oldUrl = "https://previous-cdn.example.test/assets/" + objectKey.replace(".png", "%2Epng") + "?v=1";
        var menu = save(null, null, null, oldUrl);
        sweep();
        now = now.plus(GRACE.multipliedBy(2));
        sweep();
        assertThat(objects).containsKey(objectKey);

        save(menu, null, null, null);
        now = now.plus(GRACE).minusSeconds(1);
        save(menu, null, url, null);
        now = now.plus(GRACE);
        sweep();
        assertThat(objects).containsKey(objectKey);
        save(menu, null, null, null);
        now = now.plus(GRACE).plusSeconds(1);
        sweep();
        assertThat(objects).doesNotContainKey(objectKey);
        assertExpired(oldUrl);
    }

    @Test
    void waitsForAnInFlightMenuSaveBeforeDecidingWhetherAnExpiredImageIsUnused() throws Exception {
        String image = upload();
        sweep();
        now = now.plus(GRACE).plusSeconds(1);
        var saving = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        var inventoried = new CountDownLatch(1);
        doAnswer(call -> {
            inventoried.countDown();
            return list(call.getArgument(0));
        }).when(s3).listObjectsV2(any(ListObjectsV2Request.class));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var writer = executor.submit(() -> transactions.executeWithoutResult(status -> {
                save(null, image, null, null);
                saving.countDown();
                try {
                    assertThat(commit.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException ex) {
                    throw new IllegalStateException(ex);
                }
            }));
            assertThat(saving.await(10, TimeUnit.SECONDS)).isTrue();
            var reader = executor.submit(this::sweep);
            assertThat(inventoried.await(10, TimeUnit.SECONDS)).isTrue();
            assertThatExceptionOfType(TimeoutException.class).isThrownBy(() -> reader.get(250, TimeUnit.MILLISECONDS));
            commit.countDown();
            writer.get(10, TimeUnit.SECONDS);
            reader.get(10, TimeUnit.SECONDS);
            assertThat(objects).containsKey(key(image));
            verify(s3, never()).deleteObject(any(DeleteObjectRequest.class));
        } finally {
            commit.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void retriesStorageFailuresAndRejectsConcurrentAndLaterSavesOfARetiredUrl() throws Exception {
        String canceled = upload();
        sweep();
        now = now.plus(GRACE).plusSeconds(1);
        var attempted = new CountDownLatch(1);
        var releaseStorage = new CountDownLatch(1);
        doAnswer(call -> {
            attempted.countDown();
            assertThat(releaseStorage.await(10, TimeUnit.SECONDS)).isTrue();
            throw S3Exception.builder().statusCode(503).message("simulated S3 interruption").build();
        }).doAnswer(call -> delete(call.getArgument(0))).when(s3).deleteObject(any(DeleteObjectRequest.class));
        var executor = Executors.newSingleThreadExecutor();
        try {
            var running = executor.submit(this::sweep);
            assertThat(attempted.await(10, TimeUnit.SECONDS)).isTrue();
            assertExpired(canceled);
            releaseStorage.countDown();
            running.get(10, TimeUnit.SECONDS);
        } finally {
            releaseStorage.countDown();
            executor.shutdownNow();
        }
        assertThat(objects).containsKey(key(canceled));
        sweep();
        assertThat(objects).isEmpty();
        assertExpired(canceled);
    }

    private void assertExpired(String url) {
        assertThatExceptionOfType(BaseException.class).isThrownBy(() -> save(null, url, null, null))
                .satisfies(error -> assertThat(error.getStatus()).isEqualTo(CATALOG_IMAGE_EXPIRED));
    }

    private String upload() {
        return storage.upload(new MockMultipartFile("file", "test.png", "image/png", png));
    }

    private static String key(String url) {
        return URI.create(url).getPath().substring(1);
    }

    private void sweep() {
        cleanup.sweep(now);
    }

    private MenuDetail save(MenuDetail original, String menuImage, String groupImage, String choiceImage) {
        var oldGroup = original == null ? null : original.optionGroups().get(0);
        var item = new MenuWrite.Item(oldGroup == null ? null : oldGroup.items().get(0).id(),
                "바닐라", null, choiceImage, 0, 0);
        var group = new MenuWrite.Group(oldGroup == null ? null : oldGroup.id(), "시럽", null, groupImage,
                false, false, List.of(item));
        var input = new MenuWrite(category, "라테", null, menuImage, 1000, 1000, MenuStatus.ON_SALE, false, List.of(group));
        return original == null ? menus.create(input) : menus.replace(original.id(), input);
    }

    private ListObjectsV2Response list(ListObjectsV2Request request) {
        assertThat(request.bucket()).isEqualTo(BUCKET);
        assertThat(request.prefix()).isEqualTo(PREFIX);
        var keys = objects.keySet().stream().filter(key -> key.startsWith(PREFIX))
                .filter(key -> request.continuationToken() == null || key.compareTo(request.continuationToken()) > 0)
                .toList();
        var page = keys.stream().limit(pageSize)
                .map(key -> S3Object.builder().key(key).lastModified(objects.get(key)).build()).toList();
        boolean more = keys.size() > page.size();
        return ListObjectsV2Response.builder().contents(page).isTruncated(more)
                .nextContinuationToken(more ? page.get(page.size() - 1).key() : null).build();
    }

    private DeleteObjectResponse delete(DeleteObjectRequest request) {
        assertThat(request.bucket()).isEqualTo(BUCKET);
        objects.remove(request.key());
        return DeleteObjectResponse.builder().build();
    }
}
