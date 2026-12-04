package com.lifeledger.passport.service;

/**
 * Makes the PNG QR code printed on a product. Callers depend on this interface; Spring injects
 * {@link CachingQrCodeGenerator} (the Proxy), which delegates to {@link ZxingQrCodeGenerator}.
 */
public interface QrCodeGenerator {

    int MIN_SIZE = 128;
    int MAX_SIZE = 1024;
    int DEFAULT_SIZE = 300;

    /**
     * @param text   what the QR encodes (the public passport URL)
     * @param pixels width and height, clamped to {@value #MIN_SIZE}-{@value #MAX_SIZE}
     * @return PNG bytes
     */
    byte[] png(String text, int pixels);

    static int clampSize(int pixels) {
        return Math.clamp(pixels, MIN_SIZE, MAX_SIZE);
    }
}
