package com.payflow.payment.config;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListenerContainer;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KafkaErrorHandlerConfigTest {

    @Test
    @SuppressWarnings("unchecked")
    void shouldRouteNonRetryableIllegalArgumentExceptionDirectlyToDlt() {
        KafkaTemplate<String, Object> kafkaTemplate = mock(KafkaTemplate.class);
        when(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        KafkaErrorHandlerConfig config = new KafkaErrorHandlerConfig();
        CommonErrorHandler handler = config.kafkaErrorHandler(kafkaTemplate, 10L, 2.0, 100L, 3);
        assertInstanceOf(DefaultErrorHandler.class, handler);

        ConsumerRecord<String, Object> record =
                new ConsumerRecord<>("fraud.checked", 0, 1L, "pay-bad", "{\"paymentId\":\"bad\"}");
        Consumer<?, ?> consumer = mock(Consumer.class);
        MessageListenerContainer container = mock(MessageListenerContainer.class);

        ((DefaultErrorHandler) handler).handleOne(
                new IllegalArgumentException("Invalid UUID"),
                record,
                consumer,
                container);

        verify(kafkaTemplate, times(1)).send(argThat((org.apache.kafka.clients.producer.ProducerRecord<String, Object> pr) ->
                "fraud.checked.DLT".equals(pr.topic())
                        && "pay-bad".equals(pr.key())
                        && pr.headers().lastHeader("kafka_dlt-original-topic") != null
                        && pr.headers().lastHeader("kafka_dlt-exception-message") != null));
        assertEquals(new TopicPartition("fraud.checked.DLT", 0),
                new TopicPartition(record.topic() + KafkaErrorHandlerConfig.DLT_SUFFIX, record.partition()));
    }
}
