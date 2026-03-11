package com.sktang.cronscheduler.queue;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "queue.type", havingValue = "sqs")
@Slf4j
public class SqsExecutionQueue implements ExecutionQueue {

    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;

    @Value("${queue.sqs.queue-url}")
    private String queueUrl;

    @Override
    public void enqueue(ExecutionMessage message) {
        try {
            String body = objectMapper.writeValueAsString(message);
            SendMessageRequest request = SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(body)
                    .build();
            sqsClient.sendMessage(request);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize ExecutionMessage for SQS", e);
        }
    }

    @Override
    public ExecutionMessage poll() {
        ReceiveMessageRequest request = ReceiveMessageRequest.builder()
                .queueUrl(queueUrl)
                .maxNumberOfMessages(1)
                .waitTimeSeconds(0)
                .build();

        ReceiveMessageResponse response = sqsClient.receiveMessage(request);
        if (response.messages().isEmpty()) {
            return null;
        }

        var sqsMessage = response.messages().get(0);
        String body = sqsMessage.body();
        try {
            ExecutionMessage message = objectMapper.readValue(body, ExecutionMessage.class);

            // Delete immediately after receiving, mirroring Redis list semantics
            DeleteMessageRequest deleteRequest = DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(sqsMessage.receiptHandle())
                    .build();
            sqsClient.deleteMessage(deleteRequest);

            return message;
        } catch (Exception e) {
            log.warn("Failed to deserialize SQS message, deleting. Error: {}", e.getMessage());
            DeleteMessageRequest deleteRequest = DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(sqsMessage.receiptHandle())
                    .build();
            sqsClient.deleteMessage(deleteRequest);
            return null;
        }
    }
}

