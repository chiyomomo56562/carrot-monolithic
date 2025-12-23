package com.carrot.app.global.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class KafkaConfig {

        @Value("${spring.kafka.producer.bootstrap-servers}")
        private String bootstrapServers;

        // 메시지 발송자
        @Bean
        public ProducerFactory<String, Object> producerFactory(ObjectMapper objectMapper) {
                Map<String, Object> configProps = new HashMap<>();
                configProps.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
                configProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
                configProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);

                return new DefaultKafkaProducerFactory<>(configProps,
                                new StringSerializer(),
                                new JsonSerializer<>(objectMapper));
        }

        // 메시지 발송 도구
        @Bean
        public KafkaTemplate<String, Object> kafkaTemplate(ProducerFactory<String, Object> producerFactory) {
                return new KafkaTemplate<>(producerFactory);
        }

        // 리스너 엔진
        // @KafkaListener를 사용할 수 있도록 설정
        @Bean
        public ConcurrentKafkaListenerContainerFactory<String, Object> kafkaListenerContainerFactory(
                        ConsumerFactory<String, Object> consumerFactory) {
                ConcurrentKafkaListenerContainerFactory<String, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();
                factory.setConsumerFactory(consumerFactory);
                return factory;
        }

        // 메시지 수신자
        @Bean
        public ConsumerFactory<String, Object> consumerFactory(ObjectMapper objectMapper) {
                Map<String, Object> configProps = new HashMap<>();
                configProps.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
                configProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
                configProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JsonDeserializer.class);

                // Json 역직렬화
                JsonDeserializer<Object> deserializer = new JsonDeserializer<>(objectMapper);
                // Json 역직렬화를 위한 허용 패키지
                // *이 아닌 패키지 지정 필요
                deserializer.addTrustedPackages("*");

                return new DefaultKafkaConsumerFactory<>(configProps,
                                new StringDeserializer(),
                                deserializer);
        }
}
