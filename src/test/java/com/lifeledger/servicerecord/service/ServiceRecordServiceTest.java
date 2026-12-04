package com.lifeledger.servicerecord.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.HistoryAccessPolicy;
import com.lifeledger.lookup.ProductDirectory;
import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.RepairShopDirectory;
import com.lifeledger.servicerecord.domain.Part;
import com.lifeledger.servicerecord.domain.ServiceRecord;
import com.lifeledger.servicerecord.domain.ServiceType;
import com.lifeledger.servicerecord.dto.PartUsageRequest;
import com.lifeledger.servicerecord.dto.ServiceRecordRequest;
import com.lifeledger.servicerecord.dto.ServiceRecordResponse;
import com.lifeledger.servicerecord.mapper.ServiceRecordMapper;
import com.lifeledger.servicerecord.repository.PartRepository;
import com.lifeledger.servicerecord.repository.ServiceRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceRecordServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final Long SHOP_MANAGER = 20L;
    private static final Long SHOP_ID = 2L;
    private static final Long PRODUCT_ID = 5L;

    @Mock private ServiceRecordRepository records;
    @Mock private PartRepository parts;
    @Mock private ProductDirectory products;
    @Mock private RepairShopDirectory shops;
    @Mock private HistoryAccessPolicy access;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;

    private ServiceRecordService service;

    @BeforeEach
    void setUp() {
        ServiceRecordMapper mapper = Mappers.getMapper(ServiceRecordMapper.class);
        service = new ServiceRecordService(records, parts, mapper, products, shops, access, currentUser, events,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(shops.findNames(anyCollection())).thenReturn(Map.of(SHOP_ID, "FixIt Khulna"));
    }

    @Test
    void create_byApprovedShop_savesRecordWithParts_andPublishesAuditEvent() {
        loggedInAsShopManager();
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product("ACTIVE")));
        Part battery = part(3L, "Battery 56Wh");
        when(parts.findAllById(any())).thenReturn(List.of(battery));
        when(records.save(any(ServiceRecord.class))).thenAnswer(inv -> saved(inv.getArgument(0), 17L, NOW));

        ServiceRecordResponse response = service.create(PRODUCT_ID,
                request(List.of(new PartUsageRequest(3L, 1, null))));

        assertThat(response.id()).isEqualTo(17L);
        assertThat(response.repairShop().name()).isEqualTo("FixIt Khulna");
        assertThat(response.parts()).singleElement().satisfies(line -> {
            assertThat(line.name()).isEqualTo("Battery 56Wh");
            assertThat(line.genuine()).isTrue();
        });
        assertThat(response.editableUntil()).isEqualTo(NOW.plus(Duration.ofHours(24)));

        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().action()).isEqualTo("SERVICE_RECORD_CREATED");
        assertThat(event.getValue().entityId()).isEqualTo(17L);
    }

    @Test
    void create_whenUserHasNoApprovedShop_throwsForbidden() {
        when(currentUser.currentUserId()).thenReturn(SHOP_MANAGER);
        when(shops.findApprovedShopIdByManager(SHOP_MANAGER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(PRODUCT_ID, request(List.of())))
                .isInstanceOf(ForbiddenException.class);
        verify(records, never()).save(any());
    }

    @Test
    void create_forUnknownProduct_throwsNotFound() {
        loggedInAsShopManager();
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(PRODUCT_ID, request(List.of())))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void create_forArchivedProduct_throwsConflict() {
        loggedInAsShopManager();
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product("ARCHIVED")));

        assertThatThrownBy(() -> service.create(PRODUCT_ID, request(List.of())))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void create_withDuplicatePart_throwsBusinessRule() {
        loggedInAsShopManager();
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product("ACTIVE")));

        var duplicated = List.of(new PartUsageRequest(3L, 1, true), new PartUsageRequest(3L, 2, true));

        assertThatThrownBy(() -> service.create(PRODUCT_ID, request(duplicated)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void create_withUnknownPart_throwsNotFound() {
        loggedInAsShopManager();
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product("ACTIVE")));
        when(parts.findAllById(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.create(PRODUCT_ID, request(List.of(new PartUsageRequest(99L, 1, true)))))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void update_after24Hours_throwsConflict() {
        loggedInAsShopManager();
        ServiceRecord old = saved(newRecord(), 17L, NOW.minus(Duration.ofHours(25)));
        when(records.findWithPartsById(17L)).thenReturn(Optional.of(old));

        assertThatThrownBy(() -> service.update(17L, request(List.of())))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("24 hours");
    }

    @Test
    void update_byAnotherShop_throwsForbidden() {
        when(currentUser.currentUserId()).thenReturn(99L);
        when(shops.findApprovedShopIdByManager(99L)).thenReturn(Optional.of(777L));
        when(records.findWithPartsById(17L)).thenReturn(Optional.of(saved(newRecord(), 17L, NOW)));

        assertThatThrownBy(() -> service.update(17L, request(List.of())))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void update_withinWindow_changesDetails() {
        loggedInAsShopManager();
        ServiceRecord record = saved(newRecord(), 17L, NOW.minus(Duration.ofHours(2)));
        when(records.findWithPartsById(17L)).thenReturn(Optional.of(record));

        ServiceRecordRequest change = new ServiceRecordRequest(LocalDate.of(2026, 11, 27), ServiceType.MAINTENANCE,
                "Cleaned fan", new BigDecimal("500.00"), null, List.of());
        ServiceRecordResponse response = service.update(17L, change);

        assertThat(response.serviceType()).isEqualTo(ServiceType.MAINTENANCE);
        assertThat(response.description()).isEqualTo("Cleaned fan");
        verify(events).publishEvent(any(AuditableEvent.class));
    }

    @Test
    void voidRecord_byAdmin_voids_andPublishesEvent() {
        when(currentUser.currentUserId()).thenReturn(1L);
        when(currentUser.hasRole("ADMIN")).thenReturn(true);
        ServiceRecord record = saved(newRecord(), 17L, NOW);
        when(records.findWithPartsById(17L)).thenReturn(Optional.of(record));

        service.voidRecord(17L, "  Entered on the wrong product ");

        assertThat(record.isVoided()).isTrue();
        assertThat(record.getVoidReason()).isEqualTo("Entered on the wrong product");
        assertThat(record.getVoidedAt()).isEqualTo(NOW);
        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().action()).isEqualTo("SERVICE_RECORD_VOIDED");
    }

    @Test
    void voidRecord_alreadyVoided_throwsConflict() {
        when(currentUser.currentUserId()).thenReturn(1L);
        when(currentUser.hasRole("ADMIN")).thenReturn(true);
        ServiceRecord record = saved(newRecord(), 17L, NOW);
        record.voidRecord("first", NOW);
        when(records.findWithPartsById(17L)).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service.voidRecord(17L, "again")).isInstanceOf(ConflictException.class);
    }

    @Test
    void voidRecord_byStranger_throwsForbidden() {
        when(currentUser.currentUserId()).thenReturn(50L);
        when(currentUser.hasRole("ADMIN")).thenReturn(false);
        when(shops.findApprovedShopIdByManager(50L)).thenReturn(Optional.empty());
        when(records.findWithPartsById(17L)).thenReturn(Optional.of(saved(newRecord(), 17L, NOW)));

        assertThatThrownBy(() -> service.voidRecord(17L, "reason")).isInstanceOf(ForbiddenException.class);
    }

    private void loggedInAsShopManager() {
        when(currentUser.currentUserId()).thenReturn(SHOP_MANAGER);
        when(shops.findApprovedShopIdByManager(SHOP_MANAGER)).thenReturn(Optional.of(SHOP_ID));
    }

    private static ServiceRecordRequest request(List<PartUsageRequest> partLines) {
        return new ServiceRecordRequest(LocalDate.of(2026, 11, 28), ServiceType.REPAIR,
                "Replaced battery and cleaned fan", new BigDecimal("4500.00"),
                "https://example.com/invoice-123.pdf", partLines);
    }

    private static ProductInfo product(String status) {
        return new ProductInfo(PRODUCT_ID, 3L, status, "Dell", "XPS 13", NOW.minus(Duration.ofDays(300)));
    }

    private static ServiceRecord newRecord() {
        return new ServiceRecord(PRODUCT_ID, SHOP_ID, LocalDate.of(2026, 11, 28), ServiceType.REPAIR,
                "Replaced battery", new BigDecimal("4500.00"), null);
    }

    private static ServiceRecord saved(ServiceRecord record, Long id, Instant createdAt) {
        ReflectionTestUtils.setField(record, "id", id);
        ReflectionTestUtils.setField(record, "createdAt", createdAt);
        return record;
    }

    private static Part part(Long id, String name) {
        Part part = new Part(name, "PN-" + id, "BATTERY");
        ReflectionTestUtils.setField(part, "id", id);
        return part;
    }
}
