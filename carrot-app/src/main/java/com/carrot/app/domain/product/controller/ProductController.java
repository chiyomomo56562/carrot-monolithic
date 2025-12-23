package com.carrot.app.domain.product.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.carrot.app.domain.product.dto.ProductCreateRequest;
import com.carrot.app.domain.product.dto.ProductDetailResponse;
import com.carrot.app.domain.product.dto.ProductResponse;
import com.carrot.app.domain.product.dto.ProductUpdateRequest;
import com.carrot.app.domain.product.service.ProductService;
import com.carrot.app.global.exception.FileSizeException;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10MB

    // 1. 상품 등록 기능
    @PostMapping(value = "/products", consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    public ResponseEntity<ProductResponse> createProduct(
            @Valid @RequestPart("request") ProductCreateRequest request,
            @AuthenticationPrincipal String email) { // JWT filter puts email or userDetails
        for (MultipartFile file : request.getFiles()) {
            if (file.getSize() > MAX_FILE_SIZE) {
                throw new FileSizeException("이미지 파일의 크기는 10MB 이하로 설정해주세요.");
            }
        }
        return ResponseEntity.ok(productService.createProduct(request, email));
    }

    // 2. 상품 목록 조회 (검색 기능 없는 간단한 조회, 태그별로 보기 기능)
    @GetMapping("/products")
    public ResponseEntity<Page<ProductResponse>> getProducts(
            @RequestParam(required = false) Long categoryId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(productService.getProducts(categoryId, pageable));
    }

    // 3. 상품 상세 정보 조회 기능
    @GetMapping("/products/{productId}")
    public ResponseEntity<ProductDetailResponse> getProductDetail(
            @PathVariable Long productId) {
        return ResponseEntity.ok(productService.getProductDetail(productId));
    }

    // 4. 상품 정보 수정 기능
    @PatchMapping("/products/{productId}")
    public ResponseEntity<ProductResponse> updateProduct(
            @PathVariable Long productId,
            @Valid @RequestBody ProductUpdateRequest request,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(productService.updateProduct(productId, request, email));
    }
}
