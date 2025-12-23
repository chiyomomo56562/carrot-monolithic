package com.carrot.app.domain.search.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.springframework.data.domain.PageImpl;

import com.carrot.app.domain.search.document.ProductDocument;
import com.carrot.app.domain.search.dto.SearchProductResponse;
import com.carrot.app.global.exception.SearchException;

import java.util.List;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchService {

        private final OpenSearchClient openSearchClient;

        @Value("${opensearch.product-index}")
        private String productIndex;

        public Page<SearchProductResponse> searchProducts(String query, Pageable pageable) {
                try {
                        if (query == null || query.isBlank()) {
                                // Keep it simple for empty query or implement match_all
                                return Page.empty(); // Or match_all
                        }

                        SearchRequest searchRequest = new SearchRequest.Builder()
                                        .index(productIndex)
                                        .query(q -> q
                                                        .bool(b -> b
                                                                        .must(m -> m
                                                                                        .multiMatch(mm -> mm
                                                                                                        .fields("title^3",
                                                                                                                        "description")
                                                                                                        .query(query)
                                                                                                        .analyzer("nori")))
                                                                        .filter(f -> f
                                                                                        .term(t -> t
                                                                                                        .field("status")
                                                                                                        .value(v -> v.stringValue(
                                                                                                                        "ON_SALE"))))))
                                        .from((int) pageable.getOffset())
                                        .size(pageable.getPageSize())
                                        .build();

                        SearchResponse<ProductDocument> searchResponse = openSearchClient
                                        .search(searchRequest, ProductDocument.class);

                        List<SearchProductResponse> responses = searchResponse.hits().hits().stream()
                                        .map(hit -> SearchProductResponse.from(hit.source()))
                                        .collect(Collectors.toList());

                        return new PageImpl<>(responses, pageable,
                                        searchResponse.hits().total().value());

                } catch (Exception e) {
                        log.error("OpenSearch search failed", e);
                        throw new SearchException("Search failed");
                }
        }
}
