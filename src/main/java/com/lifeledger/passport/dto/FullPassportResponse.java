package com.lifeledger.passport.dto;

import com.lifeledger.ownership.dto.OwnershipHistoryResponse;
import com.lifeledger.ownership.dto.TimelineEvent;
import com.lifeledger.ownership.dto.UserRef;
import com.lifeledger.product.dto.ProductResponse;
import com.lifeledger.servicerecord.dto.ServiceRecordResponse;
import com.lifeledger.warranty.dto.WarrantyResponse;

import java.util.List;

/**
 * The full passport for the owner, a buyer holding an active access grant, or an ADMIN:
 * product details with serial number, current owner, warranties, every service record
 * (voided ones labelled), ownership history and the merged timeline.
 */
public record FullPassportResponse(
        ProductResponse product,
        UserRef owner,
        List<PassportLabel> labels,
        List<WarrantyResponse> warranties,
        List<ServiceRecordResponse> serviceRecords,
        List<OwnershipHistoryResponse> ownershipHistory,
        List<TimelineEvent> timeline) {
}
