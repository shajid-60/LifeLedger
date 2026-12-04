package com.lifeledger.ownership.service;

import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.lookup.WarrantyInfo;
import com.lifeledger.ownership.domain.OwnershipTransfer;
import com.lifeledger.ownership.dto.TimelineEvent;
import com.lifeledger.ownership.dto.TimelineEventType;
import com.lifeledger.servicerecord.domain.ServiceType;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService.Summary;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Factory pattern: one creation method per timeline source. */
class TimelineEventFactoryTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:15:30Z");

    private final TimelineEventFactory factory = new TimelineEventFactory();

    @Test
    void registered_keepsExactInstant() {
        TimelineEvent event = factory.registered(new ProductInfo(5L, 3L, "ACTIVE", "Dell", "XPS 13", NOW));

        assertThat(event).isEqualTo(new TimelineEvent(NOW, TimelineEventType.OWNERSHIP,
                "Product registered: Dell XPS 13", 5L, null));
    }

    @Test
    void service_startOfDayUtc_labelsVoided_andHandlesUnknownShop() {
        Summary voided = new Summary(17L, LocalDate.of(2026, 11, 19), ServiceType.REPAIR, "FixIt Khulna", true, NOW);
        Summary noShop = new Summary(18L, LocalDate.of(2026, 11, 20), ServiceType.INSPECTION, null, false, NOW);

        TimelineEvent first = factory.service(voided);
        assertThat(first.date()).isEqualTo(Instant.parse("2026-11-19T00:00:00Z"));
        assertThat(first.type()).isEqualTo(TimelineEventType.SERVICE);
        assertThat(first.title()).isEqualTo("REPAIR by FixIt Khulna");
        assertThat(first.voided()).isTrue();

        assertThat(factory.service(noShop).title()).isEqualTo("INSPECTION by " + TimelineEventFactory.UNKNOWN_SHOP);
    }

    @Test
    void transferCompleted_namesRecipientWhenKnown() {
        OwnershipTransfer transfer = new OwnershipTransfer(5L, 3L, 7L);
        transfer.accept(NOW);
        transfer.complete(NOW.plusSeconds(60));

        assertThat(factory.transferCompleted(transfer, new UserInfo(7L, "Buyer One", "b@example.com", true)))
                .satisfies(e -> {
                    assertThat(e.date()).isEqualTo(NOW.plusSeconds(60));
                    assertThat(e.type()).isEqualTo(TimelineEventType.OWNERSHIP);
                    assertThat(e.title()).isEqualTo("Ownership transferred to Buyer One");
                    assertThat(e.voided()).isNull();
                });
        assertThat(factory.transferCompleted(transfer, null).title()).isEqualTo("Ownership transferred");
    }

    @Test
    void warrantyStarted_startOfDayUtc_withEndDateInTitle() {
        TimelineEvent event = factory.warrantyStarted(
                new WarrantyInfo(9L, "Dell Care", LocalDate.of(2026, 6, 1), LocalDate.of(2027, 6, 1)));

        assertThat(event).isEqualTo(new TimelineEvent(Instant.parse("2026-06-01T00:00:00Z"),
                TimelineEventType.WARRANTY, "Warranty started: Dell Care (until 2027-06-01)", 9L, null));
    }
}
