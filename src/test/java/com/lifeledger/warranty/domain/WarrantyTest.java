package com.lifeledger.warranty.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WarrantyTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2027, 1, 1);

    @Test
    void isActiveOn_includesBothEnds() {
        Warranty warranty = new Warranty(1L, "Dell Care", START, END, null);

        assertThat(warranty.isActiveOn(START.minusDays(1))).isFalse();
        assertThat(warranty.isActiveOn(START)).isTrue();
        assertThat(warranty.isActiveOn(END)).isTrue();
        assertThat(warranty.isActiveOn(END.plusDays(1))).isFalse();
    }

    @Test
    void endMustBeAfterStart() {
        assertThatThrownBy(() -> new Warranty(1L, "Dell Care", START, START, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
