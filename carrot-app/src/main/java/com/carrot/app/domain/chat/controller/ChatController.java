package com.carrot.app.domain.chat.controller;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import java.security.Principal;
import org.springframework.security.core.Authentication;

import com.carrot.app.domain.chat.document.ChatMessage;
import com.carrot.app.domain.chat.service.ChatService;

import com.carrot.app.domain.chat.dto.ChatRoomResponse;
import com.carrot.app.domain.chat.dto.ChatRoomCreateRequest;
import com.carrot.app.domain.chat.dto.ChatMessageRequest;
import com.carrot.app.domain.chat.dto.ChatMessageResponse;
import com.carrot.app.global.security.CustomUserDetails;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/chats")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    /**
     * WebSocket 메시지 처리 (Text 전용)
     */
    @MessageMapping("/message")
    public void message(ChatMessage message) {
        log.info("principal check");
        // if (principal == null) {
        // log.error("### WebSocket message received but principal is NULL! ###");
        // return;
        // }
        log.info("### principal is not null");

        // CustomUserDetails customUserDetails = (CustomUserDetails) ((Authentication)
        // principal).getPrincipal();
        // 메시지를 보낸 유저를 인증된 유저로 덮어 씌움
        // message.setSenderId(customUserDetails.getId());

        log.info("### Received authenticated WebSocket message: room={}, sender={}, content={} ###",
                message.getRoomId(), message.getSenderId(), message.getContent());
        chatService.sendMessage(message);
    }

    /**
     * 채팅 메시지 전송 (REST API - Image 지원)
     */
    @PostMapping(value = "/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatMessageResponse> sendChatMessage(
            @RequestPart("request") ChatMessageRequest request,
            @RequestPart(value = "image", required = false) MultipartFile image,
            @AuthenticationPrincipal CustomUserDetails customUserDetails) {
        log.info("Received REST chat message request: room={}, type={}", request.getRoomId(), request.getType());
        return ResponseEntity.ok(chatService.sendMessage(customUserDetails.getId(), request, image));
    }

    /**
     * 채팅 기록 조회 API
     * page=0&size=20
     */
    @GetMapping("/rooms/{roomId}/messages")
    public ResponseEntity<Slice<ChatMessage>> getChatHistory(
            @PathVariable String roomId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(chatService.getChatHistory(roomId, pageable));
    }

    /**
     * 채팅방 생성
     */
    @PostMapping("/rooms")
    public ResponseEntity<ChatRoomResponse> createChatRoom(
            @RequestBody ChatRoomCreateRequest request,
            @AuthenticationPrincipal CustomUserDetails customUserDetails) {
        return ResponseEntity.ok(chatService.createChatRoom(request, customUserDetails.getId()));
    }

    // 채팅방 조회
    @GetMapping("/rooms")
    public ResponseEntity<Slice<ChatRoomResponse>> getChatRooms(
            @AuthenticationPrincipal CustomUserDetails customUserDetails,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(chatService.getChatRooms(customUserDetails.getId(), pageable));
    }
}
