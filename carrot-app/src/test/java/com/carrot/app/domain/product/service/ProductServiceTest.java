package com.carrot.app.domain.product.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.carrot.app.domain.category.entity.Category;
import com.carrot.app.domain.category.repository.CategoryRepository;
import com.carrot.app.domain.product.dto.ProductCreateRequest;
import com.carrot.app.domain.product.dto.ProductDetailResponse;
import com.carrot.app.domain.product.dto.ProductEvent;
import com.carrot.app.domain.product.dto.ProductResponse;
import com.carrot.app.domain.product.entity.Product;
import com.carrot.app.domain.product.repository.ProductRepository;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.infra.kafka.producer.ProductEventProducer;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @InjectMocks
    private ProductService productService;

    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductImageService productImageService;
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private ProductEventProducer productEventProducer;
    @Mock
    private ValueOperations<String, Object> valueOperations;

    @BeforeEach
    void setUp() {
        // Handle self-injection for AOP/Transactional calls
        // In unit tests, we usually mock the self-invocation or skip AOP.
        // Here we can inject the mock/spy of ProductService into itself if needed.
        // Since we are testing logic, we can inject the real instance or a spy.
        // For 'createProduct' calling 'createProductInsideTransaction', simple 'this'
        // usage works if not proxied.
        // But the code uses 'private ProductService productService;' field.
        ReflectionTestUtils.setField(productService, "productService", productService);
    }

    @Test
    @DisplayName("상품 등록 성공")
    void createProduct_success() {
        // given
        String userEmail = "seller@example.com";
        ProductCreateRequest request = ProductCreateRequest.builder()
                .title("Product")
                .description("Desc")
                .price(10000)
                .categoryId(1L)
                .location("Seoul")
                .files(List.of(mock(MultipartFile.class)))
                .build();

        User seller = User.builder().email(userEmail).build();
        Category category = Category.builder().id(1L).build();
        Product savedProduct = Product.builder()
                .id(1L)
                .seller(seller)
                .category(category)
                .title(request.getTitle())
                .status(Product.Status.ON_SALE)
                .build();

        when(productImageService.uploadImages(anyList())).thenReturn(List.of("http://img.url"));
        when(userRepository.findByEmail(userEmail)).thenReturn(Optional.of(seller));
        when(categoryRepository.findById(request.getCategoryId())).thenReturn(Optional.of(category));
        when(productRepository.save(any(Product.class))).thenReturn(savedProduct);

        // when
        ProductResponse response = productService.createProduct(request, userEmail);

        // then
        assertNotNull(response);
        assertEquals(savedProduct.getId(), response.getId());

        verify(productImageService).uploadImages(anyList());
        verify(productRepository).save(any(Product.class));
        verify(productEventProducer).send(savedProduct.getId(), ProductEvent.EventType.CREATED);
    }

    @Test
    @DisplayName("상품 상세 조회 - Redis Cache Hit")
    void getProductDetail_cacheHit() {
        // given
        Long productId = 1L;
        ProductDetailResponse cachedResponse = ProductDetailResponse.builder()
                .id(productId)
                .title("Cached Product")
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(cachedResponse);

        // when
        ProductDetailResponse response = productService.getProductDetail(productId);

        // then
        assertEquals(cachedResponse.getId(), response.getId());
        assertEquals(cachedResponse.getTitle(), response.getTitle());

        // Verify DB was NOT called
        verify(productRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("상품 상세 조회 - Redis Cache Miss (DB 조회)")
    void getProductDetail_cacheMiss() {
        // given
        Long productId = 1L;
        User seller = User.builder().id(10L).nickname("Seller").build();
        Product product = Product.builder()
                .id(productId)
                .seller(seller)
                .title("DB Product")
                .description("Desc")
                .price(10000)
                .category(Category.builder().id(1L).build())
                .location("Seoul")
                .status(Product.Status.ON_SALE)
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null); // Cache Miss
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        // when
        ProductDetailResponse response = productService.getProductDetail(productId);

        // then
        assertEquals(product.getId(), response.getId());
        assertEquals(product.getTitle(), response.getTitle());

        // Verify Cache Set (Jitter logic makes ttl variable)
        verify(valueOperations).set(anyString(), any(ProductDetailResponse.class), anyLong(), eq(TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("상품 삭제")
    void deleteProduct_success() {
        // given
        Long productId = 1L;
        String userEmail = "seller@example.com";
        User seller = User.builder().email(userEmail).build();
        Product product = Product.builder().id(productId).seller(seller).build();

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        // when
        productService.deleteProduct(productId, userEmail);

        // then
        verify(productRepository).delete(product);
        verify(productEventProducer).send(productId, ProductEvent.EventType.DELETED);
        verify(redisTemplate, atLeastOnce()).delete(anyString());
    }
}
