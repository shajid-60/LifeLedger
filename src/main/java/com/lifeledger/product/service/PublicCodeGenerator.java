package com.lifeledger.product.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Makes the unguessable code behind a product's public passport URL and QR: {@code LL} followed
 * by 10 characters of Crockford Base32 (no I, L, O or U, so it reads well when printed), e.g.
 * {@code LL7K2M9QXH4R}. 50 random bits: collisions are rare and the caller retries on one.
 */
@Component
public class PublicCodeGenerator {

    static final String PREFIX = "LL";
    static final int RANDOM_LENGTH = 10;
    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();

    private final SecureRandom random = new SecureRandom();

    public String next() {
        StringBuilder code = new StringBuilder(PREFIX.length() + RANDOM_LENGTH).append(PREFIX);
        for (int i = 0; i < RANDOM_LENGTH; i++) {
            code.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return code.toString();
    }
}
