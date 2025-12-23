package com.carrot.app.domain.product.dto;

public record ProductEvent(Long productId, EventType type) {
    public enum EventType {
        CREATED,
        UPDATED,
        DELETED
    }
}
