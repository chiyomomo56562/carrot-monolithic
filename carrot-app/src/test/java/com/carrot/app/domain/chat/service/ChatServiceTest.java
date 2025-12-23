package com.carrot.app.domain.chat.service;

import com.carrot.app.domain.chat.document.ChatMessage;
import com.carrot.app.domain.chat.document.ChatRoom;
import com.carrot.app.domain.chat.dto.*;
import com.carrot.app.domain.chat.repository.ChatRepository;
import com.carrot.app.domain.chat.repository.ChatRoomRepository;
import com.carrot.app.domain.product.entity.Product;
import com.carrot.app.domain.product.repository.ProductRepository;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.global.exception.ChatRoomNotFoundException;
import com.carrot.app.global.exception.ProductNotFoundException;
import com.carrot.app.global.exception.UserNotFoundException;
import com.carrot.app.infra.s3.S3Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @InjectMocks
    private ChatService chatService;

    @Mock
    private ChatRepository chatRepository;

    @Mock
    private ChatRoomRepository chatRoomRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private S3Service s3Service;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    private User buyer;
    private User seller;
    private Product product;
    private ChatRoom chatRoom;

    @BeforeEach
    void setUp() {
        buyer = User.builder()
                .id(1L)
                .nickname("buyer")
                .profileImageUrl("buyer-pfp")
                .build();

        seller = User.builder()
                .id(2L)
                .nickname("seller")
                .profileImageUrl("seller-pfp")
                .build();

        product = Product.builder()
                .id(10L)
                .seller(seller)
                .title("Product title")
                .build();

        chatRoom = ChatRoom.builder()
                .productId(product.getId())
                .sellerId(seller.getId())
                .buyerId(buyer.getId())
                .build();
    }

    @Test
    @DisplayName("채팅방 생성 - 성공 (새로운 채팅방)")
    void createChatRoom_Success_New() {
        // given
        ChatRoomCreateRequest request = new ChatRoomCreateRequest(product.getId());
        given(productRepository.findById(product.getId())).willReturn(Optional.of(product));
        given(userRepository.findById(buyer.getId())).willReturn(Optional.of(buyer));
        given(chatRoomRepository.findByProductIdAndBuyerId(product.getId(), buyer.getId()))
                .willReturn(Optional.empty());
        given(chatRoomRepository.save(any(ChatRoom.class))).willReturn(chatRoom);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);

        // when
        ChatRoomResponse response = chatService.createChatRoom(request, buyer.getId());

        // then
        assertThat(response).isNotNull();
        assertThat(response.getRoomId()).isEqualTo(chatRoom.getId());
        assertThat(response.getSellerId()).isEqualTo(seller.getId());
        assertThat(response.getBuyerId()).isEqualTo(buyer.getId());
        verify(chatRoomRepository).save(any(ChatRoom.class));
        verify(redisTemplate.opsForValue()).set(anyString(), anyString(), anyLong(), any());
    }

    @Test
    @DisplayName("채팅방 생성 - 성공 (이미 존재하는 채팅방)")
    void createChatRoom_Success_Existing() {
        // given
        ChatRoomCreateRequest request = new ChatRoomCreateRequest(product.getId());
        given(productRepository.findById(product.getId())).willReturn(Optional.of(product));
        given(userRepository.findById(buyer.getId())).willReturn(Optional.of(buyer));
        given(chatRoomRepository.findByProductIdAndBuyerId(product.getId(), buyer.getId()))
                .willReturn(Optional.of(chatRoom));
        given(redisTemplate.opsForValue()).willReturn(valueOperations);

        // when
        ChatRoomResponse response = chatService.createChatRoom(request, buyer.getId());

        // then
        assertThat(response).isNotNull();
        assertThat(response.getRoomId()).isEqualTo(chatRoom.getId());
        verify(chatRoomRepository, never()).save(any(ChatRoom.class));
    }

    @Test
    @DisplayName("채팅방 생성 - 실패 (상품 없음)")
    void createChatRoom_Fail_ProductNotFound() {
        // given
        ChatRoomCreateRequest request = new ChatRoomCreateRequest(product.getId());
        given(productRepository.findById(product.getId())).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> chatService.createChatRoom(request, buyer.getId()))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    @DisplayName("메시지 전송 (REST) - 성공 (텍스트)")
    void sendMessage_REST_Success_Text() {
        // given
        ChatMessageRequest request = new ChatMessageRequest(chatRoom.getId(), "Hello", ChatMessage.MessageType.TEXT);
        ChatMessage message = ChatMessage.builder()
                .roomId(chatRoom.getId())
                .senderId(buyer.getId())
                .content("Hello")
                .type(ChatMessage.MessageType.TEXT)
                .createdAt(LocalDateTime.now())
                .build();

        given(chatRoomRepository.findById(chatRoom.getId())).willReturn(Optional.of(chatRoom));
        given(chatRepository.save(any(ChatMessage.class))).willReturn(message);

        // when
        ChatMessageResponse response = chatService.sendMessage(buyer.getId(), request, null);

        // then
        assertThat(response).isNotNull();
        assertThat(response.getContent()).isEqualTo("Hello");
        verify(chatRepository).save(any(ChatMessage.class));
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(ChatRoom.class));
        verify(eventPublisher).publishEvent(any(ChatEvent.class));
    }

    @Test
    @DisplayName("메시지 전송 (REST) - 성공 (이미지)")
    void sendMessage_REST_Success_Image() {
        // given
        MultipartFile multipartFile = mock(MultipartFile.class);
        given(multipartFile.isEmpty()).willReturn(false);
        given(s3Service.uploadOptimizedImage(multipartFile)).willReturn("s3-image-url");

        ChatMessageRequest request = new ChatMessageRequest(chatRoom.getId(), null, ChatMessage.MessageType.IMAGE);
        ChatMessage message = ChatMessage.builder()
                .roomId(chatRoom.getId())
                .senderId(buyer.getId())
                .imageUrl("s3-image-url")
                .type(ChatMessage.MessageType.IMAGE)
                .createdAt(LocalDateTime.now())
                .build();

        given(chatRoomRepository.findById(chatRoom.getId())).willReturn(Optional.of(chatRoom));
        given(chatRepository.save(any(ChatMessage.class))).willReturn(message);

        // when
        ChatMessageResponse response = chatService.sendMessage(buyer.getId(), request, multipartFile);

        // then
        assertThat(response).isNotNull();
        assertThat(response.getImageUrl()).isEqualTo("s3-image-url");
        verify(s3Service).uploadOptimizedImage(multipartFile);
    }

    @Test
    @DisplayName("메시지 전송 (REST) - 실패 (채팅방 없음)")
    void sendMessage_REST_Fail_RoomNotFound() {
        // given
        ChatMessageRequest request = new ChatMessageRequest("999", "Hello", ChatMessage.MessageType.TEXT);
        given(chatRoomRepository.findById("999")).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> chatService.sendMessage(buyer.getId(), request, null))
                .isInstanceOf(ChatRoomNotFoundException.class);
    }

    @Test
    @DisplayName("메시지 전송 (WS) - 성공")
    void sendMessage_WS_Success() {
        // given
        ChatMessage message = ChatMessage.builder()
                .roomId(chatRoom.getId())
                .senderId(buyer.getId())
                .content("WS Message")
                .type(ChatMessage.MessageType.TEXT)
                .build();

        ChatMessage savedMessage = ChatMessage.builder()
                .roomId(chatRoom.getId())
                .senderId(buyer.getId())
                .content("WS Message")
                .type(ChatMessage.MessageType.TEXT)
                .createdAt(LocalDateTime.now())
                .build();

        given(chatRoomRepository.findById(chatRoom.getId())).willReturn(Optional.of(chatRoom));
        given(chatRepository.save(any(ChatMessage.class))).willReturn(savedMessage);

        // when
        chatService.sendMessage(message);

        // then
        verify(chatRepository).save(message);
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(ChatRoom.class));
        verify(eventPublisher).publishEvent(any(ChatEvent.class));
    }

    @Test
    @DisplayName("채팅방 목록 조회 - 성공")
    void getChatRooms_Success() {
        // given
        Slice<ChatRoom> rooms = new SliceImpl<>(List.of(chatRoom));
        given(chatRoomRepository.findBySellerIdOrBuyerIdOrderByLastMessageSentAtDesc(anyLong(), anyLong(),
                any(Pageable.class)))
                .willReturn(rooms);
        given(userRepository.findById(seller.getId())).willReturn(Optional.of(seller));
        given(userRepository.findById(buyer.getId())).willReturn(Optional.of(buyer));

        // when
        Slice<ChatRoomResponse> response = chatService.getChatRooms(buyer.getId(), Pageable.unpaged());

        // then
        assertThat(response).hasSize(1);
        assertThat(response.getContent().get(0).getRoomId()).isEqualTo(chatRoom.getId());
    }

    @Test
    @DisplayName("읽음 처리 - 성공")
    void markAsRead_Success() {
        // when
        chatService.markAsRead(chatRoom.getId(), buyer.getId());

        // then
        verify(chatRepository).updateIsReadByRoomIdAndSenderIdNot(chatRoom.getId(), buyer.getId());
    }
}
