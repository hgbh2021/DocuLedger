package com.docledger.service;

import com.docledger.model.HashResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Batch Scheduler Service — accumulates document registration requests
 * and commits them as a batch on a timer or when the queue reaches a threshold.
 *
 * For demo: interval is configurable in seconds (default 30s).
 * For production: would be minutes/hours.
 */
@Service
public class BatchSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(BatchSchedulerService.class);

    private final CommitService commitService;

    @Value("${docledger.batch.max-queue-size:10}")
    private int maxQueueSize;

    // Thread-safe queue of pending documents
    private final CopyOnWriteArrayList<PendingDocument> pendingQueue = new CopyOnWriteArrayList<>();

    public BatchSchedulerService(CommitService commitService) {
        this.commitService = commitService;
    }

    /**
     * Add a document to the pending queue.
     * If the queue reaches maxQueueSize, triggers an immediate batch commit.
     */
    public QueueResult queueDocument(CommitService.DocumentRegistrationRequest request,
                                      String submitterId) {
        PendingDocument pending = new PendingDocument(request, submitterId);
        pendingQueue.add(pending);

        log.info("Document queued: docId={}, queue size={}/{}",
                request.getDocumentId(), pendingQueue.size(), maxQueueSize);

        // Check if we should trigger immediate batch
        if (pendingQueue.size() >= maxQueueSize) {
            log.info("Queue threshold reached ({}), triggering immediate batch commit", maxQueueSize);
            CommitService.BatchCommitResult result = flushQueue();
            return new QueueResult(true, pendingQueue.size(), result);
        }

        return new QueueResult(false, pendingQueue.size(), null);
    }

    /**
     * Scheduled batch commit — runs every N seconds (configured in application.yml).
     * Flushes all pending documents into a single Merkle batch.
     */
    @Scheduled(fixedDelayString = "${docledger.batch.interval-seconds:30}000")
    public void scheduledFlush() {
        if (pendingQueue.isEmpty()) {
            return; // Nothing to batch
        }

        log.info("Scheduled batch trigger: flushing {} pending documents", pendingQueue.size());
        flushQueue();
    }

    /**
     * Flush all pending documents into a batch.
     */
    public synchronized CommitService.BatchCommitResult flushQueue() {
        if (pendingQueue.isEmpty()) {
            return null;
        }

        // Snapshot and clear the queue
        List<PendingDocument> toCommit = new ArrayList<>(pendingQueue);
        pendingQueue.clear();

        // Group by submitter (for simplicity, use the first submitter)
        String submitterId = toCommit.get(0).submitterId;

        List<CommitService.DocumentRegistrationRequest> requests = toCommit.stream()
                .map(p -> p.request)
                .toList();

        try {
            CommitService.BatchCommitResult result = commitService.commitBatch(requests, submitterId);
            log.info("Batch committed via scheduler: batchId={}, docs={}",
                    result.getBatchId(), result.getDocumentCount());
            return result;
        } catch (Exception e) {
            log.error("Failed to commit batch, re-queuing {} documents", toCommit.size(), e);
            pendingQueue.addAll(toCommit); // Re-queue on failure
            throw e;
        }
    }

    /**
     * Get current queue size.
     */
    public int getQueueSize() {
        return pendingQueue.size();
    }

    // Inner classes
    private static class PendingDocument {
        final CommitService.DocumentRegistrationRequest request;
        final String submitterId;

        PendingDocument(CommitService.DocumentRegistrationRequest request, String submitterId) {
            this.request = request;
            this.submitterId = submitterId;
        }
    }

    public static class QueueResult {
        private final boolean batchTriggered;
        private final int currentQueueSize;
        private final CommitService.BatchCommitResult batchResult;

        public QueueResult(boolean batchTriggered, int currentQueueSize,
                           CommitService.BatchCommitResult batchResult) {
            this.batchTriggered = batchTriggered;
            this.currentQueueSize = currentQueueSize;
            this.batchResult = batchResult;
        }

        public boolean isBatchTriggered() { return batchTriggered; }
        public int getCurrentQueueSize() { return currentQueueSize; }
        public CommitService.BatchCommitResult getBatchResult() { return batchResult; }
    }
}
