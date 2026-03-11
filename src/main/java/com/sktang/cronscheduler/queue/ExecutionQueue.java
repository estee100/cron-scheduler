package com.sktang.cronscheduler.queue;

public interface ExecutionQueue {

    /**
     * Enqueue a new execution message for processing.
     */
    void enqueue(ExecutionMessage message);

    /**
     * Poll the next available execution message, or return null if none are available.
     * Implementations should remove the message from the underlying queue once returned.
     */
    ExecutionMessage poll();
}

