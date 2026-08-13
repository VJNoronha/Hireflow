package com.hireflow.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@Slf4j
public class KafkaProducerService {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public KafkaProducerService(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Data
    public static class RecruitmentEvent {
        private String eventId = UUID.randomUUID().toString();
        private String eventType;
        private Object payload;
        private long timestamp = Instant.now().toEpochMilli();

        public RecruitmentEvent(String eventType, Object payload) {
            this.eventType = eventType;
            this.payload = payload;
        }
    }

    public void sendEvent(String topic, String eventType, Object payload) {
        try {
            RecruitmentEvent event = new RecruitmentEvent(eventType, payload);
            String message = objectMapper.writeValueAsString(event);
            log.info("Publishing Kafka event [Type: {}] to topic: {}", eventType, topic);
            kafkaTemplate.send(topic, eventType, message);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize Kafka event payload", e);
        }
    }
}
