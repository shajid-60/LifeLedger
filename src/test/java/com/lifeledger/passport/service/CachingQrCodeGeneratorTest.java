package com.lifeledger.passport.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Proxy pattern: the caching proxy only calls the real generator on a cache miss. */
class CachingQrCodeGeneratorTest {

    /** Stand-in for the real subject that records every call. */
    private static final class CountingGenerator implements QrCodeGenerator {
        final List<String> calls = new ArrayList<>();

        @Override
        public byte[] png(String text, int pixels) {
            calls.add(pixels + "|" + text);
            return (pixels + "|" + text).getBytes();
        }
    }

    private final CountingGenerator target = new CountingGenerator();

    @Test
    void sameRequestTwice_rendersOnce_returnsSameImage() {
        CachingQrCodeGenerator proxy = new CachingQrCodeGenerator(target, 10);

        byte[] first = proxy.png("https://x/passport/LL1", 300);
        byte[] second = proxy.png("https://x/passport/LL1", 300);

        assertThat(second).isEqualTo(first);
        assertThat(target.calls).containsExactly("300|https://x/passport/LL1");
    }

    @Test
    void differentTextOrSize_isRenderedSeparately_sizesClampedBeforeCaching() {
        CachingQrCodeGenerator proxy = new CachingQrCodeGenerator(target, 10);

        proxy.png("A", 300);
        proxy.png("B", 300);
        proxy.png("A", 500);
        proxy.png("A", 5_000);   // clamped to 1024
        proxy.png("A", 1024);    // same key as above: cached

        assertThat(target.calls).containsExactly("300|A", "300|B", "500|A", "1024|A");
    }

    @Test
    void leastRecentlyUsedEntryIsEvicted() {
        CachingQrCodeGenerator proxy = new CachingQrCodeGenerator(target, 2);

        proxy.png("A", 300);
        proxy.png("B", 300);
        proxy.png("A", 300);     // A is now the most recently used
        proxy.png("C", 300);     // evicts B
        proxy.png("A", 300);     // still cached
        proxy.png("B", 300);     // rendered again

        assertThat(proxy.cachedEntries()).isEqualTo(2);
        assertThat(target.calls).containsExactly("300|A", "300|B", "300|C", "300|B");
    }

    @Test
    void callersGetCopies_soTheCachedImageCannotBeChanged() {
        CachingQrCodeGenerator proxy = new CachingQrCodeGenerator(target, 10);

        byte[] first = proxy.png("A", 300);
        first[0] = 'X';

        assertThat(proxy.png("A", 300)[0]).isEqualTo((byte) '3');
    }

    @Test
    void realSubject_producesPng() {
        byte[] png = new ZxingQrCodeGenerator().png("https://lifeledger.example/passport/LL7K2M9QXH4R", 10);

        assertThat(png).startsWith(0x89, 'P', 'N', 'G');
    }
}
