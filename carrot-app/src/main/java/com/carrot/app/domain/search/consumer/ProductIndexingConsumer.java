package com.carrot.app.domain.search.consumer;

import com.carrot.app.domain.product.dto.ProductEvent;
import com.carrot.app.domain.product.entity.Product;
import com.carrot.app.domain.product.repository.ProductRepository;
import com.carrot.app.domain.search.document.ProductDocument;
import com.carrot.app.domain.search.repository.ProductSearchRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductIndexingConsumer {

    private final ProductRepository productRepository;
    private final ProductSearchRepository productSearchRepository;

    @KafkaListener(topics = "${spring.kafka.properties.topic.product-event}", groupId = "product-indexing-group")
    @Transactional(readOnly = true)
    public void consume(ProductEvent event) {
        log.info("Consumed product event: {}", event);

        switch (event.type()) {
            case CREATED, UPDATED -> {
                Product product = productRepository.findById(event.productId())
                        .orElseThrow(() -> new IllegalArgumentException("Product not found: " + event.productId()));
                ProductDocument document = ProductDocument.from(product);
                productSearchRepository.save(document);
                log.info("Indexed product: {}", event.productId());
            }
            case DELETED -> {
                productSearchRepository.deleteById(event.productId());
                log.info("Deleted product index: {}", event.productId());
            }
        }
    }
}
