package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.menu.entity.CatalogImageRecord;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOption;
import com.example.cafemanagementsystem.domains.menu.payload.MenuWrite;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.CATALOG_IMAGE_EXPIRED;

@Service
@RequiredArgsConstructor
public class CatalogImageLifecycle {
    private final EntityManager entities;
    private final CatalogImageKeys keys;
    private final Clock clock;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reserveUpload(String key) {
        if (!keys.ownsKey(key)) throw new IllegalArgumentException("Unmanaged upload key");
        if (lock(key, true).isRetiring()) throw new BaseException(CATALOG_IMAGE_EXPIRED);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void uploaded(String key, Instant now) {
        if (!keys.ownsKey(key)) throw new IllegalArgumentException("Unmanaged upload key");
        var row = lock(key, true);
        if (row.isRetiring()) throw new BaseException(CATALOG_IMAGE_EXPIRED);
        row.unreferenced(now.toEpochMilli());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void menuChange(MenuItem previous, List<MenuOption> groups, MenuWrite write) {
        Set<String> oldUrls = new HashSet<>();
        if (previous != null) oldUrls.add(previous.getImageUrl());
        for (var group : groups) {
            oldUrls.add(group.getOptionImageUrl());
            for (var choice : group.getOptionItems()) oldUrls.add(choice.getItemImageUrl());
        }
        Set<String> requestedUrls = new HashSet<>();
        requestedUrls.add(write.imageUrl());
        for (var group : write.optionGroups()) {
            requestedUrls.add(group.imageUrl());
            for (var choice : group.items()) requestedUrls.add(choice.imageUrl());
        }
        for (String url : requestedUrls) {
            if (!oldUrls.contains(url) && keys.isForeignCatalogUrl(url)) throw new BaseException(CATALOG_IMAGE_EXPIRED);
        }
        Set<String> oldKeys = managedKeys(oldUrls);
        Set<String> requested = managedKeys(requestedUrls);

        // All menus acquire per-object locks in the same order, including keys moved between fields.
        var affected = new TreeSet<>(oldKeys);
        affected.addAll(requested);
        for (String key : affected) {
            var row = lock(key, keys.canDiscover());
            if (requested.contains(key)) {
                if (row == null) {
                    // A shared local prefix may also contain files created against other databases.
                    if (!oldKeys.contains(key) && !hasReference(key)) throw new BaseException(CATALOG_IMAGE_EXPIRED);
                } else {
                    if (row.isRetiring()) throw new BaseException(CATALOG_IMAGE_EXPIRED);
                    row.referenced();
                }
            } else if (row != null) {
                row.unreferenced(clock.millis());
            }
        }
    }

    private Set<String> managedKeys(Set<String> urls) {
        Set<String> result = new HashSet<>();
        for (String url : urls) keys.keyForUrl(url).ifPresent(result::add);
        return result;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public boolean claimIfDue(String key, Instant now, Duration grace) {
        if (!keys.canSweep() || !keys.ownsKey(key)) return false;
        if (grace.isNegative() || grace.isZero()) throw new IllegalArgumentException("Grace must be positive");
        var row = lock(key, keys.canDiscover());
        if (row == null) return false;
        if (hasReference(key)) {
            row.referenced();
            return false;
        }
        if (row.getUnreferencedSinceMs() == null) {
            // Legacy uploads have no trustworthy last-detach timestamp. Start their full grace now.
            row.unreferenced(now.toEpochMilli());
            return false;
        }
        if (row.getUnreferencedSinceMs() > now.minus(grace).toEpochMilli()) return false;
        // The worker deletes only after this transaction commits. Retain the row across crashes and retries.
        row.retire();
        return true;
    }

    private CatalogImageRecord lock(String key, boolean create) {
        String id = keys.bucket() + "/" + key;
        if (create) {
            // MySQL and H2 MySQL mode serialize concurrent first sight of the same object on its unique key.
            entities.createNativeQuery("""
                    insert into catalog_image_lifecycle (storage_id, retiring) values (:id, false)
                    on duplicate key update storage_id = storage_id
                    """).setParameter("id", id).executeUpdate();
        }
        return entities.find(CatalogImageRecord.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    private boolean hasReference(String key) {
        String filename = key.substring(key.lastIndexOf('/') + 1);
        // Include percent-encoded paths and all retained rows, regardless of sale, visibility or withdrawal.
        var candidates = entities.createQuery("""
                select m.imageUrl from MenuItem m where locate(:name, m.imageUrl) > 0 or locate('%', m.imageUrl) > 0
                union all
                select g.optionImageUrl from MenuOption g where locate(:name, g.optionImageUrl) > 0 or locate('%', g.optionImageUrl) > 0
                union all
                select c.itemImageUrl from MenuOptionItem c where locate(:name, c.itemImageUrl) > 0 or locate('%', c.itemImageUrl) > 0
                """, String.class).setParameter("name", filename).getResultList();
        return candidates.stream().anyMatch(url -> keys.keyForUrl(url).filter(key::equals).isPresent());
    }
}
