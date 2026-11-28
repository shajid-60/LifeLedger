package com.lifeledger.servicerecord.dto;

public record PartLineResponse(Long partId, String name, String partNumber, int quantity, boolean genuine) {
}
