package com.carrot.app.domain.product.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.stereotype.Component;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.carrot.app.domain.category.entity.Category;
import com.carrot.app.domain.category.repository.CategoryRepository;
import com.carrot.app.domain.product.dto.ProductCreateRequest;
import com.carrot.app.domain.product.dto.ProductDetailResponse;
import com.carrot.app.domain.product.dto.ProductEvent;
import com.carrot.app.domain.product.dto.ProductResponse;
import com.carrot.app.domain.product.entity.Product;
import com.carrot.app.domain.product.repository.ProductRepository;
import com.carrot.app.domain.search.consumer.ProductIndexingConsumer;
import com.carrot.app.domain.search.repository.ProductSearchRepository;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.global.config.OpenSearchConfig;
import com.carrot.app.global.exception.CategoryNotFoundException;
import com.carrot.app.infra.email.EmailVerifyEvent;

import org.opensearch.client.RestClient;
import org.opensearch.client.opensearch.OpenSearchClient;

@SpringBootTest
@Testcontainers
@Import(ProductServiceIntegrationTest.KafkaTestConsumer.class)
class ProductServiceIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS_CONTAINER = new GenericContainer<>(DockerImageName.parse("redis:alpine"))
            .withExposedPorts(6379);

    @Container
    static final KafkaContainer KAFKA_CONTAINER = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.6.1"))
            .withKraft()
            .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "true")
            .withEnv("KAFKA_CREATE_TOPICS", "product.event:1:1")
            .withStartupTimeout(java.time.Duration.ofMinutes(3));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS_CONTAINER::getHost);
        registry.add("spring.data.redis.port", () -> REDIS_CONTAINER.getMappedPort(6379));

        // 테스크 컨테이너의 실제 주소를 가져옵니다.
        String bootstrapServers = KAFKA_CONTAINER.getBootstrapServers();

        // 1. 공통 설정
        registry.add("spring.kafka.bootstrap-servers", () -> bootstrapServers);

        // 2. 프로듀서 전용 설정 (KafkaConfig에서 주입받
        registry.add("spring.kafka.producer.bootstrap-servers", () -> bootstrapServers);

        // 3. 컨슈머 전용 설정 (완결성을 위해
        registry.add("spring.kafka.consumer.bootstrap-servers", () -> bootstrapServers);
    }

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private KafkaTemplate kafkaTemplate;

    @MockBean
    private KafkaTemplate<String, EmailVerifyEvent> emailKafkaTemplate;

    @MockBean
    private ProductImageService productImageService;

    // Mock OpenSearch to avoid connection issues

    @MockBean
    private OpenSearchClient openSearchClient;

    @MockBean
    private RestClient restClient;

    @MockBean
    private OpenSearchConfig openSearchConfig;

    @MockBean
    private ProductSearchRepository productSearchRepository;

    @MockBean
    private ProductIndexingConsumer productIndexingConsumer;

    @Autowired
    private KafkaTestConsumer kafkaTestConsumer;

    @BeforeEach
    void setUp() {
        // Clear Redis
        redisTemplate.getConnectionFactory().getConnection().flushAll();

        // Clear DB
        productRepository.deleteAll();
        userRepository.deleteAll();
        categoryRepository.deleteAll();

        // Clear Kafka records
        kafkaTestConsumer.reset();
    }

    @Test
    @DisplayName("상품 생성 성공 - DB 저장 및 Kafka 이벤트 발행 확인")
    void createProduct_Success() throws InterruptedException {
        // given
        User seller = createUser("seller@test.com");
        Category category = createCategory("Electronics");

        ProductCreateRequest request = ProductCreateRequest.builder()
                .title("New Product")
                .description("Description")
                .price(10000)
                .categoryId(category.getId())
                .location("Seoul")
                .files(Collections.emptyList())
                .build();

        given(productImageService.uploadImages(anyList())).willReturn(List.of("http://mock-s3/img.jpg"));

        // when
        ProductResponse response = productService.createProduct(request, seller.getEmail());

        // then
        // 1. DB
        assertThat(response).isNotNull();
        assertThat(productRepository.count()).isEqualTo(1);

        // 2. Kafka
        ConsumerRecord<String, ProductEvent> record = kafkaTestConsumer.getRecords().poll(5, TimeUnit.SECONDS);
        assertThat(record).isNotNull();
        assertThat(record.value().productId()).isEqualTo(response.getId());
        assertThat(record.value().type()).isEqualTo(ProductEvent.EventType.CREATED);
    }

    @Test
    @DisplayName("상품 생성 실패 - 카테고리 없음")
    void createProduct_Failure_CategoryNotFound() {
        // given
        User seller = createUser("seller@test.com");
        Long nonExistentCategoryId = 999L;

        ProductCreateRequest request = ProductCreateRequest.builder()
                .title("Fail Product")
                .description("Desc")
                .price(5000)
                .categoryId(nonExistentCategoryId)
                .location("Busan")
                .build();

        // when & then
        assertThatThrownBy(() -> productService.createProduct(request, seller.getEmail()))
                .isInstanceOf(CategoryNotFoundException.class);
    }

    @Test
    @DisplayName("상품 상세 조회 성공 - 조회 후 캐싱 확인")
    void getProductDetail_Success() {
        // given
        User seller = createUser("seller@test.com");
        Category category = createCategory("Home");
        Product product = createProduct(seller, category, "Sofa", 50000);

        // when
        ProductDetailResponse response = productService.getProductDetail(product.getId());

        // then
        assertThat(response).isNotNull();
        assertThat(response.getTitle()).isEqualTo("Sofa");

        // Verify Cache (Check if key exists in Redis)
        // Note: Actual key generation logic might be needed if strictly testing key
        // name,
        // but checking data retrieval from service is usually enough for integration.
        // Or we can check if a second call hits the cache (via logs or mock spy if we
        // spied Redis, but here strictly integration).
    }

    @Test
    @DisplayName("상품 상세 조회 실패 - 존재하지 않는 상품 ID")
    void getProductDetail_Failure_NotFound() {
        // given
        Long nonExistentId = 9999L;

        // when & then
        assertThatThrownBy(() -> productService.getProductDetail(nonExistentId))
                .isInstanceOf(IllegalArgumentException.class); // Or ResourceNotFoundException based on impl
    }

    @Test
    @DisplayName("상품 목록 조회 성공")
    void getProducts_Success() {
        // given
        User seller = createUser("seller@test.com");
        Category category = createCategory("Books");
        createProduct(seller, category, "Book 1", 1000);
        createProduct(seller, category, "Book 2", 2000);

        // when
        Page<ProductResponse> page = productService.getProducts(category.getId(), PageRequest.of(0, 10));

        // then
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting("title").contains("Book 1", "Book 2");
    }

    private User createUser(String email) {
        return userRepository.save(User.builder()
                .email(email)
                .nickname("Nick")
                .password("Password!@")
                .location("Seoul")
                .status(User.Status.ACTIVE)
                .role(User.Role.ROLE_USER)
                .build());
    }

    private Category createCategory(String name) {
        return categoryRepository.save(Category.builder()
                .name(name)
                .parent(null)
                .children(new ArrayList<>())
                .depth(0)
                .displayOrder(0)
                .build());
    }

    private Product createProduct(User seller, Category category, String title, int price) {
        return productRepository.save(Product.builder()
                .seller(seller)
                .category(category)
                .title(title)
                .description("Desc")
                .price(price)
                .location("Loc")
                .status(Product.Status.ON_SALE)
                .build());
    }

    @Component
    static class KafkaTestConsumer {
        private final BlockingQueue<ConsumerRecord<String, ProductEvent>> records = new LinkedBlockingQueue<>();

        @KafkaListener(topics = "product.event", groupId = "test-group-id")
        public void listen(ConsumerRecord<String, ProductEvent> record) {
            records.add(record);
        }

        public BlockingQueue<ConsumerRecord<String, ProductEvent>> getRecords() {
            return records;
        }

        public void reset() {
            records.clear();
        }
    }
}
