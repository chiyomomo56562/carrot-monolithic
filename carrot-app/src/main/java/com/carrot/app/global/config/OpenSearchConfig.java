package com.carrot.app.global.config;

import org.apache.http.HttpHost;
import org.opensearch.client.RestClient;
import org.opensearch.client.json.jackson.JacksonJsonpMapper;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.rest_client.RestClientTransport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenSearchConfig {
    @Value("${opensearch.host}")
    private String host;

    @Value("${opensearch.port}")
    private int port;

    @Value("${opensearch.username}")
    private String username;

    @Value("${opensearch.password}")
    private String password;

    // OpenSearch 서버와 물리적 연결을 담당
    @Bean
    public RestClient restClient() {
        return RestClient.builder(
                new HttpHost(host, port, "http"))
                .build();
    }

    // 자바 코드로 검색 쿼리를 날릴 수 있게 해주는 도구
    @Bean
    public OpenSearchClient openSearchClient(RestClient restClient) {

        // 데이터 직렬화/역직렬화 기능
        OpenSearchTransport transport = new RestClientTransport(
                restClient,
                new JacksonJsonpMapper() // JSON 매핑을 위한 ObjectMapper 사용
        );

        return new OpenSearchClient(transport);
    }
}
