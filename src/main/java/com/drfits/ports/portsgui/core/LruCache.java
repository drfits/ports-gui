package com.drfits.ports.portsgui.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Small synchronized LRU cache. Both reads and writes count as access, so a value that is
 * still being shown is not evicted while the cache is full. Capacity is fixed at construction;
 * there is no background eviction and no unbounded growth.
 */
public final class LruCache<K, V> {

    private final int maxEntries;
    private final Map<K, V> entries;

    public LruCache(int maxEntries) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        this.maxEntries = maxEntries;
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > LruCache.this.maxEntries;
            }
        };
    }

    public synchronized V get(K key) {
        return entries.get(key);
    }

    public synchronized V put(K key, V value) {
        return entries.put(key, value);
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized void clear() {
        entries.clear();
    }
}
