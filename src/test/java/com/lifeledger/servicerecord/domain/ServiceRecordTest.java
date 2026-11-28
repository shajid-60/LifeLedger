package com.lifeledger.servicerecord.domain;

import com.lifeledger.servicerecord.domain.ServiceRecord.PartUsage;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceRecordTest {

    private static final Instant CREATED = Instant.parse("2026-11-20T10:00:00Z");

    @Test
    void isEditableAt_insideWindow_true_afterWindow_false() {
        ServiceRecord record = savedRecord();

        assertThat(record.editableUntil()).isEqualTo(CREATED.plus(Duration.ofHours(24)));
        assertThat(record.isEditableAt(CREATED.plus(Duration.ofHours(23)))).isTrue();
        assertThat(record.isEditableAt(CREATED.plus(Duration.ofHours(24)))).isFalse();
    }

    @Test
    void voidRecord_setsReasonAndTime_andBlocksEditing() {
        ServiceRecord record = savedRecord();
        Instant now = CREATED.plusSeconds(60);

        record.voidRecord("Wrong product", now);

        assertThat(record.isVoided()).isTrue();
        assertThat(record.getVoidReason()).isEqualTo("Wrong product");
        assertThat(record.getVoidedAt()).isEqualTo(now);
        assertThat(record.isEditableAt(now)).isFalse();
    }

    @Test
    void voidRecord_twice_throws() {
        ServiceRecord record = savedRecord();
        record.voidRecord("first", CREATED);

        assertThatThrownBy(() -> record.voidRecord("second", CREATED)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void replaceParts_updatesExisting_addsNew_removesMissing() {
        ServiceRecord record = savedRecord();
        Part battery = part(1L, "Battery");
        Part fan = part(2L, "Fan");
        Part ssd = part(3L, "SSD");
        record.putPart(battery, 1, true);
        record.putPart(fan, 1, true);

        Map<Part, PartUsage> wanted = new LinkedHashMap<>();
        wanted.put(battery, new PartUsage(2, false));
        wanted.put(ssd, new PartUsage(1, true));
        record.replaceParts(wanted);

        assertThat(record.getParts()).extracting(line -> line.getPart().getName())
                .containsExactlyInAnyOrder("Battery", "SSD");
        ServiceRecordPart batteryLine = record.getParts().stream()
                .filter(line -> line.getPart() == battery).findFirst().orElseThrow();
        assertThat(batteryLine.getQuantity()).isEqualTo(2);
        assertThat(batteryLine.isGenuine()).isFalse();
        assertThat(batteryLine.getId()).isEqualTo(new ServiceRecordPartId(10L, 1L));
    }

    @Test
    void putPart_beforeSave_throws() {
        ServiceRecord unsaved = new ServiceRecord(5L, 2L, LocalDate.of(2026, 11, 20), ServiceType.REPAIR,
                "Battery", null, null);

        assertThatThrownBy(() -> unsaved.putPart(part(1L, "Battery"), 1, true))
                .isInstanceOf(IllegalStateException.class);
    }

    private static ServiceRecord savedRecord() {
        ServiceRecord record = new ServiceRecord(5L, 2L, LocalDate.of(2026, 11, 20), ServiceType.REPAIR,
                "Replaced battery", new BigDecimal("4500.00"), null);
        ReflectionTestUtils.setField(record, "id", 10L);
        ReflectionTestUtils.setField(record, "createdAt", CREATED);
        return record;
    }

    private static Part part(Long id, String name) {
        Part part = new Part(name, "PN-" + id, "OTHER");
        ReflectionTestUtils.setField(part, "id", id);
        return part;
    }
}
