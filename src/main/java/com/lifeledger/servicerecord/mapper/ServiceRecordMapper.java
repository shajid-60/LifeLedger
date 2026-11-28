package com.lifeledger.servicerecord.mapper;

import com.lifeledger.servicerecord.domain.Part;
import com.lifeledger.servicerecord.domain.ServiceRecord;
import com.lifeledger.servicerecord.domain.ServiceRecordPart;
import com.lifeledger.servicerecord.dto.PartLineResponse;
import com.lifeledger.servicerecord.dto.PartResponse;
import com.lifeledger.servicerecord.dto.ServiceRecordResponse;
import com.lifeledger.servicerecord.dto.ShopRef;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.Comparator;
import java.util.List;

/**
 * Entity → DTO mapping (MapStruct generates the implementation as a Spring bean).
 * The shop name comes from M1's table, so the caller passes it in as {@link Context}.
 */
@Mapper
public interface ServiceRecordMapper {

    PartResponse toResponse(Part part);

    @Mapping(target = "partId", source = "part.id")
    @Mapping(target = "name", source = "part.name")
    @Mapping(target = "partNumber", source = "part.partNumber")
    PartLineResponse toLine(ServiceRecordPart line);

    default ServiceRecordResponse toResponse(ServiceRecord record, @Context String shopName) {
        List<PartLineResponse> parts = record.getParts().stream()
                .map(this::toLine)
                .sorted(Comparator.comparing(PartLineResponse::partId))
                .toList();
        return new ServiceRecordResponse(
                record.getId(),
                record.getProductId(),
                new ShopRef(record.getRepairShopId(), shopName),
                record.getServiceDate(),
                record.getServiceType(),
                record.getDescription(),
                record.getCost(),
                record.getEvidenceUrl(),
                parts,
                record.isVoided(),
                record.getVoidReason(),
                record.getVoidedAt(),
                record.editableUntil(),
                record.getCreatedAt());
    }
}
