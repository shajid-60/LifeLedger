package com.lifeledger.product.service;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class PublicCodeGeneratorTest {

    private final PublicCodeGenerator generator = new PublicCodeGenerator();

    @Test
    void next_isPrefixedCrockfordBase32WithoutAmbiguousLetters() {
        IntStream.range(0, 500).mapToObj(i -> generator.next()).forEach(code ->
                assertThat(code).hasSize(12).matches("^LL[0-9A-HJKMNP-TV-Z]{10}$"));
    }

    @Test
    void next_doesNotRepeatInPractice() {
        Set<String> seen = new HashSet<>();
        IntStream.range(0, 10_000).forEach(i -> seen.add(generator.next()));
        assertThat(seen).hasSize(10_000);
    }
}
