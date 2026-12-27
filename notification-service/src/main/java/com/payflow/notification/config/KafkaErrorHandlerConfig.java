package com.payflow.notification.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

@Configuration
@Slf4j
public class KafkaErrorHandlerConfig {

    @Bean
    public CommonErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, Object> kafkaTemplate,
            @Value("${payflow.kafka.retry.initial-interval-ms:1000}") long initialIntervalMs,
            @Value("${payflow.kafka.retry.multiplier:2.0}") double multiplier,
            @Value("${payflow.kafka.retry.max-interval-ms:10000}") long maxIntervalMs,
            @Value("${payflow.kafka.retry.max-attempts:3}") int maxAttempts) {

        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> {
                    String dltTopic = record.topic() + ".DLT";
                    log.error("Routing failed Kafka record from {} to DLT {} (key={}): {}",
                            record.topic(), dltTopic, record.key(), ex.getMessage());
                    return new TopicPartition(dltTopic, record.partition());
                });

        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(Math.max(maxAttempts - 1, 0));
        backOff.setInitialInterval(initialIntervalMs);
        backOff.setMultiplier(multiplier);
        backOff.setMaxInterval(maxIntervalMs);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class);
        errorHandler.setRetryListeners((record, ex, attempt) ->
                log.warn("Retrying Kafka record from {} (attempt {}, key={}): {}",
                        record.topic(), attempt, record.key(), ex.getMessage()));
        return errorHandler;
    }
}
