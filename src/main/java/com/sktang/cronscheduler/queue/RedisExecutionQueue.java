package com.sktang.cronscheduler.queue;

import com.sktang.cronscheduler.config.QueueConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "queue.type", havingValue = "redis", matchIfMissing = true)
public class RedisExecutionQueue implements ExecutionQueue {

    private final RedisTemplate<String, ExecutionMessage> executionRedisTemplate;
    private final QueueConfig queueConfig;

    @Override
    public void enqueue(ExecutionMessage message) {
        executionRedisTemplate.opsForList()
                .leftPush(queueConfig.getExecutionsKey(), message);
    }

    @Override
    public ExecutionMessage poll() {
        return executionRedisTemplate.opsForList()
                .rightPop(queueConfig.getExecutionsKey());
    }
}

