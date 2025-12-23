package com.carrot.app.domain.chat.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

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

import com.carrot.app.domain.chat.document.ChatMessage;

@DataMongoTest
@Testcontainers
class ChatRepositoryTest {

    @Container
    static final MongoDBContainer MONGO_CONTAINER = new MongoDBContainer(DockerImageName.parse("mongo:6.0"));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO_CONTAINER::getReplicaSetUrl);
    }

    @Autowired
    private ChatRepository chatRepository;

    @BeforeEach
    void setUp() {
        chatRepository.deleteAll();
    }

    @Test
    @DisplayName("채팅방 ID로 메시지 목록 조회 - 생성일시 내림차순")
    void findByRoomIdOrderByCreatedAtDesc_Success() {
        // given
        String roomId = "room123";
        ChatMessage msg1 = ChatMessage.builder()
                .roomId(roomId)
                .senderId(1L)
                .content("First")
                .createdAt(LocalDateTime.now().minusMinutes(5))
                .build();
        ChatMessage msg2 = ChatMessage.builder()
                .roomId(roomId)
                .senderId(2L)
                .content("Second")
                .createdAt(LocalDateTime.now().minusMinutes(1))
                .build();

        chatRepository.save(msg1);
        chatRepository.save(msg2);

        // when
        Slice<ChatMessage> result = chatRepository.findByRoomIdOrderByCreatedAtDesc(roomId, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).getContent()).isEqualTo("Second"); // 최신순
        assertThat(result.getContent().get(1).getContent()).isEqualTo("First");
    }

    @Test
    @DisplayName("읽음 처리 성공 - 보낸 사람 제외하고 해당 방의 메시지 읽음 처리")
    void updateIsReadByRoomIdAndSenderIdNot_Success() {
        // given
        String roomId = "room123";
        Long myId = 1L;
        Long otherId = 2L;

        ChatMessage otherMsg = ChatMessage.builder()
                .roomId(roomId)
                .senderId(otherId)
                .content("Other side message")
                .isRead(false)
                .build();
        ChatMessage myMsg = ChatMessage.builder()
                .roomId(roomId)
                .senderId(myId)
                .content("My message")
                .isRead(false)
                .build();

        chatRepository.save(otherMsg);
        chatRepository.save(myMsg);

        // when
        chatRepository.updateIsReadByRoomIdAndSenderIdNot(roomId, myId);

        // then
        List<ChatMessage> messages = chatRepository.findAll();
        assertThat(messages).hasSize(2);

        ChatMessage updatedOtherMsg = messages.stream().filter(m -> m.getSenderId().equals(otherId)).findFirst().get();
        ChatMessage updatedMyMsg = messages.stream().filter(m -> m.getSenderId().equals(myId)).findFirst().get();

        assertThat(updatedOtherMsg.getIsRead()).isTrue(); // 읽음 처리됨
        assertThat(updatedMyMsg.getIsRead()).isFalse(); // 내 메시지는 그대로
    }
}
