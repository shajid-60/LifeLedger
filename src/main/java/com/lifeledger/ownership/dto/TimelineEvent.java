package com.lifeledger.ownership.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * One entry of {@code GET /products/{id}/timeline}.
 *
 * @param refId  id of the service record, ownership transfer or warranty
 * @param voided set only for SERVICE events
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TimelineEvent(Instant date, TimelineEventType type, String title, Long refId, Boolean voided) {
}
