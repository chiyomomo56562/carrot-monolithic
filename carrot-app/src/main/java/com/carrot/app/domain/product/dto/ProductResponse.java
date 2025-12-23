package com.carrot.app.domain.product.dto;

import java.time.LocalDateTime;

import com.carrot.app.domain.product.entity.Product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductResponse {
    private Long id;
    private String title;
    private Integer price;
    private String location;
    private String thumbnailUrl;
    private String status;
    private LocalDateTime createdAt;
    private Integer chatCount;

    public static ProductResponse from(Product product) {
        return ProductResponse.builder()
                .id(product.getId())
                .title(product.getTitle())
                .price(product.getPrice())
                .location(product.getLocation())
                .thumbnailUrl(product.getThumbnailUrl())
                .status(product.getStatus().name())
                .createdAt(product.getCreatedAt())
                .build();
    }
}
