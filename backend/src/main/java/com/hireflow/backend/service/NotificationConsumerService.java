package com.hireflow.backend.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class NotificationConsumerService {

    @KafkaListener(topics = "recruitment-events", groupId = "hireflow-group")
    public void consumeRecruitmentEvent(String message) {
        log.info("Notification Service received event message: {}", message);
        // In a real system, this would send an email/SMS notification to recruiters or candidates.
    }
}
