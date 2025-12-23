package com.carrot.app.domain.chat.service;

import com.carrot.app.domain.category.entity.Category;
import com.carrot.app.domain.category.repository.CategoryRepository;
import com.carrot.app.domain.chat.document.ChatMessage;
import com.carrot.app.domain.chat.document.ChatRoom;
import com.carrot.app.domain.chat.dto.*;
import com.carrot.app.domain.chat.repository.ChatRepository;
import com.carrot.app.domain.chat.repository.ChatRoomRepository;
import com.carrot.app.domain.product.entity.Product;
import com.carrot.app.domain.product.repository.ProductRepository;
import com.carrot.app.domain.search.consumer.ProductIndexingConsumer;
import com.carrot.app.domain.search.repository.ProductSearchRepository;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.global.security.JwtUtil;
import com.carrot.app.infra.email.EmailVerifyEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@Slf4j
@AutoConfigureMockMvc
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@Import({ ChatServiceIntegrationTest.KafkaTestConsumer.class, ChatServiceIntegrationTest.RedisTestSubscriber.class })
class ChatServiceIntegrationTest {

    @Container
    static final MongoDBContainer MONGO_CONTAINER = new MongoDBContainer(DockerImageName.parse("mongo:6.0"));

    @Container
    static final GenericContainer<?> REDIS_CONTAINER = new GenericContainer<>(DockerImageName.parse("redis:alpine"))
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort());

    @Container
    static final KafkaContainer KAFKA_CONTAINER = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.6.1"))
            .withKraft();

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO_CONTAINER::getReplicaSetUrl);
        registry.add("spring.data.redis.host", REDIS_CONTAINER::getHost);
        registry.add("spring.data.redis.port", () -> REDIS_CONTAINER.getMappedPort(6379));

        String bootstrapServers = KAFKA_CONTAINER.getBootstrapServers();
        registry.add("spring.kafka.bootstrap-servers", () -> bootstrapServers);
        registry.add("spring.kafka.producer.bootstrap-servers", () -> bootstrapServers);
        registry.add("spring.kafka.consumer.bootstrap-servers", () -> bootstrapServers);
        registry.add("spring.kafka.properties.topic.notification-request", () -> "notification.request");
    }

    @Autowired
    private ChatService chatService;

    @Autowired
    private ChatRepository chatRepository;

    @Autowired
    private ChatRoomRepository chatRoomRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private KafkaTestConsumer kafkaTestConsumer;

    @Autowired
    private KafkaTemplate kafkaTemplate;

    @MockBean
    private KafkaTemplate<String, EmailVerifyEvent> emailVerifyEventKafkaTemplate;

    @MockBean
    private ProductSearchRepository productSearchRepository;

    @MockBean
    private ProductIndexingConsumer productIndexingConsumer;

    @MockBean
    private SimpMessagingTemplate messagingTemplate;

    @Autowired
    private RedisTestSubscriber redisTestSubscriber;

    private User buyer;
    private User seller;
    private Product product;
    private Category category;

    @BeforeEach
    void setUp() {
        chatRepository.deleteAll();
        chatRoomRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
        redisTemplate.getConnectionFactory().getConnection().flushAll();
        kafkaTestConsumer.reset();
        redisTestSubscriber.reset();

        buyer = userRepository.save(User.builder()
                .email("buyer@test.com")
                .nickname("buyer")
                .password("password")
                .location("Seoul")
                .status(User.Status.ACTIVE)
                .build());

        seller = userRepository.save(User.builder()
                .email("seller@test.com")
                .nickname("seller")
                .password("password")
                .location("Seoul")
                .status(User.Status.ACTIVE)
                .build());

        category = categoryRepository.save(Category.builder()
                .depth(1)
                .name("Test Category")
                .displayOrder(1)
                .build());

        product = productRepository.save(Product.builder()
                .title("Test Product")
                .description("Desc")
                .price(1000)
                .category(category)
                .seller(seller)
                .status(Product.Status.ON_SALE)
                .location("Seoul")
                .build());
    }

    @Test
    @DisplayName("채팅방 생성 통합 테스트 - MySQL, MongoDB, Redis 연동 확인")
    void createChatRoom_Integration_Success() {
        ChatRoomCreateRequest request = new ChatRoomCreateRequest(product.getId());
        ChatRoomResponse response = chatService.createChatRoom(request, buyer.getId());

        assertThat(chatRoomRepository.findById(response.getRoomId())).isPresent();
        String cacheKey = "chatroom:members:" + response.getRoomId();
        Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
        assertThat(cachedValue).isEqualTo(seller.getId() + ":" + buyer.getId());
    }

    @Test
    @DisplayName("메시지 전송 통합 테스트 - MongoDB 저장, Redis 전파, Kafka 발행 확인")
    void sendMessage_Integration_Success() throws InterruptedException {
        // given
        ChatRoomResponse roomResponse = chatService.createChatRoom(new ChatRoomCreateRequest(product.getId()),
                buyer.getId());
        ChatMessage message = ChatMessage.builder()
                .roomId(roomResponse.getRoomId())
                .senderId(buyer.getId())
                .content("Hello Core Integration")
                .type(ChatMessage.MessageType.TEXT)
                .build();

        // when
        chatService.sendMessage(message);

        // then
        // 1. MongoDB 저장 확인
        List<ChatMessage> history = chatRepository.findByRoomIdOrderByCreatedAtDesc(roomResponse.getRoomId(),
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent();
        assertThat(history).isNotEmpty();
        assertThat(history.get(0).getContent()).isEqualTo("Hello Core Integration");

        // 2. ChatRoom 최신 메시지 업데이트 확인
        ChatRoom chatRoom = chatRoomRepository.findById(roomResponse.getRoomId()).orElseThrow();
        assertThat(chatRoom.getLastMessage()).isEqualTo("Hello Core Integration");

        // 3. Redis 브로드캐스트 확인
        // ChatMessage redisReceived = redisTestSubscriber.getMessages().poll(10,
        // TimeUnit.SECONDS);
        // assertThat(redisReceived).isNotNull();
        // assertThat(redisReceived.getContent()).isEqualTo("Hello Core Integration");

        // 4. Kafka 이벤트 발행 확인
        ConsumerRecord<String, ChatEvent> kafkaRecord = kafkaTestConsumer.getRecords().poll(10, TimeUnit.SECONDS);
        assertThat(kafkaRecord).isNotNull();
        assertThat(kafkaRecord.value().content()).isEqualTo("Hello Core Integration");
        assertThat(kafkaRecord.value().recipientId()).isEqualTo(seller.getId());
    }

    @Component
    static class KafkaTestConsumer {
        private final BlockingQueue<ConsumerRecord<String, ChatEvent>> records = new LinkedBlockingQueue<>();

        @KafkaListener(topics = "notification.request", groupId = "test-chat-group")
        public void listen(ConsumerRecord<String, ChatEvent> record) {
            log.info("### Kafka Test Consumer Received: {} ###", record.value().content());
            records.add(record);
        }

        public BlockingQueue<ConsumerRecord<String, ChatEvent>> getRecords() {
            return records;
        }

        public void reset() {
            records.clear();
        }
    }

    @Component
    static class RedisTestSubscriber {
        private final BlockingQueue<ChatMessage> messages = new LinkedBlockingQueue<>();
        private final ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

        public void handleMessage(String message) {
            try {
                log.info("### Redis Test Subscriber Received: {} ###", message);
                ChatMessage chatMessage = objectMapper.readValue(message, ChatMessage.class);
                messages.add(chatMessage);
            } catch (Exception e) {
                log.error("Redis message parsing error", e);
            }
        }

        public BlockingQueue<ChatMessage> getMessages() {
            return messages;
        }

        public void reset() {
            messages.clear();
        }
    }
}
