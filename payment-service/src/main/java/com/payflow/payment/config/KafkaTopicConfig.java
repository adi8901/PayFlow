package com.payflow.payment.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic paymentCreatedTopic() {
        return TopicBuilder.name("payment.created").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic paymentCreatedDltTopic() {
        return TopicBuilder.name("payment.created.DLT").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic fraudCheckedTopic() {
        return TopicBuilder.name("fraud.checked").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic fraudCheckedDltTopic() {
        return TopicBuilder.name("fraud.checked.DLT").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic paymentCompletedTopic() {
        return TopicBuilder.name("payment.completed").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic paymentCompletedDltTopic() {
        return TopicBuilder.name("payment.completed.DLT").partitions(1).replicas(1).build();
    }
}
