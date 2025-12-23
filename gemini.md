# Project Architecture

This document outlines the system architecture for the project, based on the provided design.

## System Overview

The system follows a monolithic architecture pattern hosted on AWS, utilizing Spring Boot for the core application logic. It integrates various managed services for data storage, caching, search, and messaging.

### 1. Client Layer
- **Client (Browser)**: The entry point for end-users, interacting with the application via HTTP/HTTPS and WebSockets.

### 2. Load Balancing
- **Application Load Balancer (ALB)**: Distributes incoming traffic across the EC2 instances to ensure high availability and fault tolerance.

### 3. Application Layer (EC2 Instance)
The core application is a **Spring Boot Monolith** running on EC2.
- **MVC Controller**: Handles incoming HTTP requests and routes them to the appropriate services.
- **Service Layer**: Contains the business logic of the application.
- **WebSocket Chat**: Manages real-time chat functionality.

### 4. Data Layer
- **MySQL**: Primary relational database for persistent storage (User data, Product data, etc.).
- **MongoDB**: Primary NoSQL database for persistent storage (Chat data, etc.).
- **Redis**: Used for caching frequently accessed data to improve performance, Real-time messaging and presence management.
- **S3**: Stores static assets such as images and files uploaded by users.
- **OpenSearch**: Provides search and indexing capabilities for the application (e.g., searching products, posts, or chat history).

### 5. Messaging & Async Processing
- **Kafka**: Message broker used for asynchronous processing and decoupling services.
    - **Producer**: The main Spring Boot application publishes events/messages.
    - **Product Indexing Consumer**: Product indexing consumer consumes messages for background processing.
    - **Chat Consumer**: Chat consumer consumes messages for background processing.
    - **Notification Consumer**: Notification consumer consumes messages for background processing.
- **Notification**: A downstream system triggered by consumers to send notifications (Push, Email) to users.

<!-- ### 6. Logging & Monitoring
- **Chat Logs (EC2)**: A separate EC2 instance dedicated to handling or storing chat logs, potentially ingesting data from Redis or the main application. -->

### 7. Security
- **Authentication**: Spring Security with JWT (JSON Web Token) or OAuth2 for secure stateless authentication.
- **Authorization**: Role-based access control (RBAC) for different user types.
- **Encryption**: BCrypt for password hashing.

### 8. API Documentation
- **Swagger / OpenAPI**: Automated API documentation for frontend-backend integration.
- **Tools**: SpringDoc OpenAPI UI.

### 9. Testing
- **Unit Tests**: JUnit for unit testing.
- **Integration Tests**: Testcontainers for integration testing.

### 10. Observability & Monitoring
- **Observability**: Grafana for metrics.
- **Monitoring**: Prometheus for monitoring and alerting.

### 11. CI/CD & Deployment
- **CI/CD**: GitHub Actions for automated testing and deployment pipelines.
- **Containerization**: Docker for consistent application environments.
- **Orchestration**: Docker Compose (local) / ECS or direct EC2 deployment (prod).

## Data Flow Highlights
1. **Web Requests**: Client -> ALB -> Spring Boot (MVC/Service) -> RDS/Redis.
2. **Chat**: Client -> ALB -> Spring Boot (WebSocket) -> Redis -> Chat Logs EC2.
3. **Search**: Data is indexed into OpenSearch for fast retrieval.
4. **Async Tasks**: Spring Boot -> Kafka -> Consumer -> Notification.
5. **File Uploads**: Client -> Spring Boot -> S3.

# Stack
- **Language**: Java 21.0.5
- **Frontend**: thymeleaf 
- **Backend**: Spring Boot 4.0.0
- **RDBMS**: MySQL 8.0.43
- **NoSQL**: MongoDB 8.0.16
- **Cache**: Redis 8.2
- **Search**: OpenSearch 2.5
- **Messaging**: Kafka 3.8
- **File Storage**: S3
- **Notification**: Push, Email, SMS
- **Load Balancing**: Application Load Balancer (ALB)
- **Observability**: Grafana 9.4
- **Monitoring**: Prometheus 2.46
- **Chat Logs**: Chat Logs EC2

# Project Directory Structure
```
├── src
│   ├── main
│   │   ├── java
│   │   │   └── com
│   │   │       └── carrot
│   │   │           └── app
|   |   |                ├── global
│   │   │                │   ├── config // 공통 설정 모듈
│   │   │                │   ├── exception // 공통 예외 모듈
│   │   │                │   ├── common // 공통 유틸 모듈
│   │   │                │   └── security // 보안 모듈
|   |   |                ├── infra
│   │   │                │   ├── email // 이메일 인프라 모듈
│   │   │                │   ├── s3 // s3 인프라 모듈
│   │   │                │   ├── kafka // kafka 인프라 모듈
│   │   │                │   └── redis // redis 인프라 모듈
│   │   │                ├── domain
│   │   │                │   ├── product // 상품 도메인 모듈
│   │   │                │   │   ├── controller
│   │   │                │   │   ├── dto
│   │   │                │   │   ├── entity (MySQL)
│   │   │                │   │   ├── repository
│   │   │                │   │   └── service
│   │   │                │   ├── chat    // 채팅 도메인 모듈
│   │   │                │   │   ├── controller (WebSocket Handler 포함)
│   │   │                │   │   ├── dto
│   │   │                │   │   ├── document (MongoDB)
│   │   │                │   │   ├── repository
│   │   │                │   │   └── service
│   │   │                │   ├── search // 검색 도메인 모듈
│   │   │                │   ├── user // 사용자 도메인 모듈
│   │   │                │   └── auth // 인증 도메인 모듈
|   |   |                └── view
│   │   └── resources
│   │       ├── application.properties
│   │       └── templates/static
│   └── test
│       └── java
│           └── com
│               └── carrot
│                   └── app
│                       └── DemoApplicationTests.java
└── build.gradle
```

# Service Restful API Specification and Todo List

## User
### 1. 회원 가입
Post /api/users/signup
UserSignUpRequest
UserSignUpResponse

### 2. 내 프로필 조회
Get /api/users/me
None
UserProfileResponse

## Auth
### 1. 로그인
Post /api/auth/login
UserLoginRequest
UserLoginResponse

### 2. 로그아웃
Post /api/auth/logout
None
SuccessMessage

### 3. 토큰 재발급
Post /api/auth/refresh
RefreshTokenRequest
AuthTokenResponse

### 4. 토큰 검증
Post /api/auth/validate
AuthTokenRequest
Boolean

## Product
### 1. 상품 등록
Post /api/products
ProductCreateRequest + File (S3 upload)
ProductResponse

### 2. 상품 목록 조회 (검색 기능 없는 간단한 조회, 페이지네이션 필요)
Get /api/products
query: page, size, sort, categoryId
Page<ProductResponse>

### 3. 상품 상세 조회
Get /api/products/{productId}
path: productId
ProductDetailResponse

### 4. 상품 정보 수정
Patch /api/products/{productId}
path: productId
ProductResponse

### 5. 상품 삭제
Delete /api/products/{productId}
path: productId
SuccessMessage

# ProductImage
### 1. 상품 이미지 등록
Post /api/products/{productId}/images
ProductImageRequest
ProductImageResponse

### 2. 상품 이미지 삭제
Delete /api/products/{productId}/images/{imageId}
path: productId, imageId
SuccessMessage

## Category
### 1. 카테고리 목록 조회
Get /api/categories
None
List<CategoryResponse>

## Search
### 1. 상품 검색 (OpenSearch연동 및 Nori 분석기 사용)
Get /api/search
query: q, page
Page<SearchProductResponse>

## Chat
### 1. 채팅방 생성
Post /api/chats/rooms
ChatRoomCreateRequest
ChatRoomResponse

### 2. 채팅방 목록 조회(최신 메시지 기준 정렬)
Get /api/chats/room
None
List<chatRoomListResponse>

### 3. 메시지 조회
Get /api/chats/{roomId}/messages
Path: RoomId
List<ChatMessageResponse>

### 5. 웹소켓 연결'
/ws-chat

### 6. 메시지 수신 (구독)
/topic/chat/room/{roomId}

### 7. 알림 (구독)
/user/queue/notifications

### 8. 메시지 전송 (발행)
/pub/chats/message/{roomId}


## System
### 1. aws s3 연동
### 2. redis 캐싱
### 3. 상품 등록/수정 시 opensearch 인덱싱 producer 구현 (kafka)
### 4. opensearch consumer 모듈 구현(kafka)
### 5. 상품 검색 api 구현 및 opensearch 연동
### 6. global exception handler 구현
### 7. api 유효성 검사 적용
### 8. health check 구현
### 9. 세션 스토어 구현

# Redis 캐싱 전략
## 1. 사용자 세션
JWT/OAuth2 인증 후 사용자 정보, Refresh Token 저장

## 2. 상품 상세 정보
GET /api/products/{productId}
ProductDetailResponse

## 3. 채팅 상태 관리
웹 소켓 연결 시 채팅방 목록, 메시지, 읽지 않은 메시지 수, 알림 

## 4. Redis Key 명명 규칙
[도메인]:[식별자]:[타입]

## 5. 캐싱 패턴
Cache-Aside:
상품 목록 조회 (lock)
상품 상세 조회 (jitter)
카테고리 목록 조회 (비동기)
채팅방 목록 조회 (jitter)
인기 검색어 조회 (비동기)
접속 중인 사용자 조회 (jitter)

Cache-Eviction:
상품 정보 수정 시
상품 정보 삭제 시

## 6. TTL
AccessToken: 15분
RefreshToken: 1일
상품 목록 조회: 10분
상품 상세 정보: 10분
카테고리 목록 조회: 1일
채팅방 목록: 5분
인기 검색어: 8시간



# OpenSearch

## 1. 인덱스 이름
[도메인]_v1 (예: product_v1, chat_history_v1)

## 2. 분석기 (Analyzer)
한국어 형태소 분석기 (Nori) 사용을 기본으로 설정.

## 3. 주요 매핑
product_v1 인덱스의 경우:
title: text (Nori Analyzer 적용)
description: text (Nori Analyzer 적용)
price: long
status: keyword (정확한 필터링/집계용)

## 4. 검색 API 연동
GET /api/search API는 OpenSearch를 통해 데이터를 조회하고, RDS를 통해 최종 검증 수행.

# kafka
## 1. 토픽 정의
|토픽 이름|생산자|소비자|메시지 페이로드|
|---|---|---|---|---|
|product.event|상품 도메인|OpenSearch Indexing Consumer|`{ productId: Long, type: "CREATED" | "UPDATED" | "DELETED" }`|
|notification.request|채팅 도메인|Notification System Consumer|`{ userId: Long, type: "CHAT" | "TRADE" | "RATING" }`|

## 2. 비동기 처리 로직
### 1. OpenSearch Indexing Consumer
입력: product.event 토픽 메시지 수신
로직: productId를 사용하여 RDS에서 최신 상품 엔티티 조회 후 , 해당 데이터를 OpenSearch product_v1 인덱스에 색인/업데이트/삭제 수행.
### 2. Notification System Consumer
입력: notification.request 토픽 메시지 수신.
로직: 메시지의 type에 따라 통지 시스템 연동 규격에 맞춰 요청을 구성하여 HTTP/HTTPS 호출.

### 3. 통지 시스템 연동 규격
|구분|내용|
|---|---|
|연동 방식|HTTP/HTTPS (POST)|
|엔드포인트|POST https://[notification-system-host]/api/v1/send|
|Request Body|JSON 형식 (application/json)|
|에러 처리| 통지 시스템 호출 실패 시 최대 3회 재시도 후 DLQ 사용|

json 예시:
{
  "targetUserId": 12345,
  "notificationType": "PUSH", // PUSH, EMAIL 하나
  "templateName": "CHAT_RECEIVED", // 알림 템플릿 구분자
  "data": { "senderNickname": "Jane", "chatRoomId": 99 } // 템플릿 변수
}

# 보안, 운영 및 배포 표준

## 1. 보안 세부 사항

| 구분 | 내용 |
| :--- | :--- |
| **인증 메커니즘** | **Stateless JWT 기반 인증**|
| **Access Token** | **만료 기간:** **15분**|
| **Refresh Token** | **만료 기간:** **1일** 별도의 Redis에 저장|
| **비밀번호 해싱** | **BCrypt** 사용, **Salt Round는 10**|
| **전송 보안** | 모든 클라이언트 통신은 **HTTPS**를 통해 암호화|

## 2. 로그 레벨 및 포맷 표준

| 구분 | 내용 |
| :--- | :--- |
| **로그 레벨 기준** | * **INFO:** 주요 비즈니스 흐름 시작/종료, 외부 시스템 호출 성공 기록. |
| | * **WARN:** 비즈니스 로직에 영향을 주지 않지만 잠재적 문제가 있는 상황 (예: 캐시 Miss). |
| | * **ERROR:** 예외 발생 및 요청 처리 실패, 데이터베이스/외부 시스템 연결 실패. |
| **로그 포맷** | **구조화된 JSON 포맷** 사용 (Grafana/Loki 연동 용이). |
| **필수 필드** | `timestamp`, `level`, `threadName`, `className`, `traceId` (필수), `message` |

## 3. CI/CD 파이프라인 상세 단계 (GitHub Actions)

| 단계 (Job Name) | 설명 | 사용 도구 |
| :--- | :--- | :--- |
| **1. Build** | Java 소스 컴파일 및 gradle 빌드 (`.jar` 파일 생성). | Java 21, gradle |
| **2. Test** | **Unit Test (JUnit)** 및 **Integration Test (Testcontainers)** 실행. | JUnit, Testcontainers |
| **3. Security Scan** | 코드 취약성 검사 | GitHub Code Scanning |
| **4. Docker Build & Push** | 빌드된 `.jar`를 포함하는 Docker Image 생성 후 **AWS ECR**에 푸시. | Docker |
| **5. Deploy** | ECR에 푸시된 최신 이미지를 사용하여 **EC2 인스턴스** 또는 **ECS 서비스** 업데이트 | AWS CLI / ECS |