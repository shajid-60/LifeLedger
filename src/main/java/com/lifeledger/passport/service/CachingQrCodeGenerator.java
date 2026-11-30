package com.lifeledger.passport.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Proxy pattern (caching proxy): stands in front of {@link ZxingQrCodeGenerator} behind the same
 * {@link QrCodeGenerator} interface, so callers cannot tell the difference. A product's public
 * code never changes, so its QR image never changes either; rendering it is CPU work, while a
 * cached copy is free. The proxy keeps the {@value #MAX_ENTRIES} most recently used images (LRU)
 * and only calls the real generator on a miss.
 *
 * <p>{@code @Primary} makes Spring inject this proxy wherever a {@code QrCodeGenerator} is
 * needed; the real subject is injected into the proxy by its bean name.
 */
@Primary
@Service
public class CachingQrCodeGenerator implements QrCodeGenerator {

    static final int MAX_ENTRIES = 256;

    private final QrCodeGenerator target;
    private final Map<String, byte[]> cache;

    @Autowired
    public CachingQrCodeGenerator(@Qualifier(ZxingQrCodeGenerator.BEAN_NAME) QrCodeGenerator target) {
        this(target, MAX_ENTRIES);
    }

    CachingQrCodeGenerator(QrCodeGenerator target, int maxEntries) {
        this.target = target;
        this.cache = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
                return size() > maxEntries;
            }
        };
    }

    @Override
    public byte[] png(String text, int pixels) {
        int size = QrCodeGenerator.clampSize(pixels);
        String key = size + "|" + text;
        byte[] image;
        synchronized (cache) {
            image = cache.get(key);
        }
        if (image == null) {
            image = target.png(text, size);
            synchronized (cache) {
                cache.put(key, image);
            }
        }
        // byte[] is mutable: hand out a copy so no caller can change the cached image
        return image.clone();
    }

    int cachedEntries() {
        synchronized (cache) {
            return cache.size();
        }
    }
}
