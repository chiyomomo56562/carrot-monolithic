package com.carrot.app.domain.chat.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.carrot.app.domain.chat.document.ChatRoom;

@DataMongoTest
@Testcontainers
class ChatRoomRepositoryTest {

    @Container
    static final MongoDBContainer MONGO_CONTAINER = new MongoDBContainer(DockerImageName.parse("mongo:6.0"));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO_CONTAINER::getReplicaSetUrl);
    }

    @Autowired
    private ChatRoomRepository chatRoomRepository;

    @BeforeEach
    void setUp() {
        chatRoomRepository.deleteAll();
    }

    @Test
    @DisplayName("상품 ID와 구매자 ID로 채팅방 조회 성공")
    void findByProductIdAndBuyerId_Success() {
        // given
        ChatRoom chatRoom = ChatRoom.builder()
                .productId(1L)
                .sellerId(10L)
                .buyerId(20L)
                .lastMessage("Hello")
                .lastMessageSentAt(LocalDateTime.now())
                .build();
        chatRoomRepository.save(chatRoom);

        // when
        Optional<ChatRoom> found = chatRoomRepository.findByProductIdAndBuyerId(1L, 20L);

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getSellerId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("사용자 ID(판매자 또는 구매자)로 채팅방 목록 조회 - 최신 메시지 순")
    void findBySellerIdOrBuyerIdOrderByLastMessageSentAtDesc_Success() {
        // given
        LocalDateTime now = LocalDateTime.now();
        ChatRoom room1 = ChatRoom.builder()
                .productId(1L)
                .sellerId(10L)
                .buyerId(20L)
                .lastMessage("Msg 1")
                .lastMessageSentAt(now.minusHours(2))
                .build();
        ChatRoom room2 = ChatRoom.builder()
                .productId(2L)
                .sellerId(20L)
                .buyerId(30L)
                .lastMessage("Msg 2")
                .lastMessageSentAt(now.minusHours(1))
                .build();

        chatRoomRepository.save(room1);
        chatRoomRepository.save(room2);

        // when: 사용자 20인 채팅방 조회 (room1에선 구매자, room2에선 판매자)
        Slice<ChatRoom> result = chatRoomRepository.findBySellerIdOrBuyerIdOrderByLastMessageSentAtDesc(20L, 20L,
                PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).getLastMessage()).isEqualTo("Msg 2"); // 최신순
        assertThat(result.getContent().get(1).getLastMessage()).isEqualTo("Msg 1");
    }
}
