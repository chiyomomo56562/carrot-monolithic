package com.carrot.app.domain.search.dto;

import com.carrot.app.domain.search.document.ProductDocument;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class SearchProductResponse {
    private String id;
    private String title;
    private String description;
    private Integer price;
    private String status;
    private String location;
    private String thumbnailUrl;
    private LocalDateTime createdAt;
    private Long categoryId;

    public static SearchProductResponse from(ProductDocument document) {
        return SearchProductResponse.builder()
                .id(document.getId())
                .title(document.getTitle())
                .description(document.getDescription())
                .price(document.getPrice())
                .status(document.getStatus())
                .location(document.getLocation())
                .thumbnailUrl(document.getThumbnailUrl())
                .createdAt(document.getCreatedAt())
                .categoryId(document.getCategoryId())
                .build();
    }
}
