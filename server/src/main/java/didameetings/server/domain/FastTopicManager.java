package didameetings.server.domain;

import didameetings.core.MeetingManager;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CompletableFuture;

/**
 * manages fast topic operations that bypass Paxos consensus
 * handles waiting for preconditions (meeting open and participant added) to be satisfied
 */
public class FastTopicManager {
    private final MeetingManager meetingManager;
    private final ExecutorService executorService;
    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<PendingTopicRequest>> waitingRequests;
    private final Object notificationLock = new Object();

    public FastTopicManager(MeetingManager meetingManager) {
        this.meetingManager = meetingManager;
        this.executorService = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "FastTopicManager-Worker");
            t.setDaemon(true);
            return t;
        });
        this.waitingRequests = new ConcurrentHashMap<>();
    }

    private static class PendingTopicRequest {
        final int meetingId;
        final int participantId;
        final int topicId;
        final CompletableFuture<Boolean> future;

        PendingTopicRequest(int meetingId, int participantId, int topicId, CompletableFuture<Boolean> future) {
            this.meetingId = meetingId;
            this.participantId = participantId;
            this.topicId = topicId;
            this.future = future;
        }
    }

    /*
     * execute a fast topic operation. If preconditions are not met, wait asynchronously
     */
    public CompletableFuture<Boolean> executeFastTopic(int meetingId, int participantId, int topicId) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        // submit to executor service for async processing
        executorService.submit(() -> {
            try {
                processTopicRequest(meetingId, participantId, topicId, future);
                // processTopicRequest either:
                // 1. Completes the future immediately (success or failure)
                // 2. Queues the request for later completion
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });

        return future;
    }

    /**
     * process a topic request. If preconditions are met, execute immediately
     * otherwise, queue the request for later processing
     */
    private void processTopicRequest(int meetingId, int participantId, int topicId, CompletableFuture<Boolean> future) {
        synchronized (meetingManager) {
            // check if we can execute immediately
            if (canExecuteTopicOperation(meetingId, participantId)) {
                System.out.println("[FastTopicManager processTopicRequest()] Preconditions met, executing topic operation immediately: meetingId=" + meetingId + ", participantId=" + participantId + ", topicId=" + topicId);
                if (participantHasHigherTopic(meetingId, participantId, topicId)) {
                    future.complete(false); // participant already has higher topic, operation fails
                    return;
                }
                boolean result = meetingManager.setTopic(meetingId, participantId, topicId);
                future.complete(result);
            } else {
                // queue the request for later processing
                System.out.println("[FastTopicManager processTopicRequest()] Preconditions not met, queueing topic operation: meetingId=" + meetingId + ", participantId=" + participantId + ", topicId=" + topicId);
                queuePendingRequest(meetingId, participantId, topicId, future);
                // future will be completed asynchronously when preconditions are met
            }
        }
    }

    private boolean participantHasHigherTopic(int meetingId, int participantId, int topicId) {
        int currentTopicAssociatedWithParticipant = meetingManager.getTopicFromParticipantInMeeting(meetingId, participantId);
        if (currentTopicAssociatedWithParticipant != -1 && currentTopicAssociatedWithParticipant >= topicId) {
            System.out.println("[FastTopicManager processTopicRequest()] Current topic " + currentTopicAssociatedWithParticipant + " of participant " + participantId + " is >= requested topic " + topicId + ", skipping operation.");
            return true; // already at or beyond requested topic
        }
        return false;
    }

    private boolean canExecuteTopicOperation(int meetingId, int participantId) {
        // case 1 -> meeting is open and participant is present
        if (meetingManager.isMeetingOpen(meetingId) && meetingManager.isParticipantInMeeting(meetingId, participantId)) {
            return true;
        }
        
        // case 2 -> meeting is closed but participant was previously added 
        if (!meetingManager.isMeetingOpen(meetingId) && meetingManager.doesMeetingExist(meetingId) && meetingManager.isParticipantInMeeting(meetingId, participantId)) {
            return true;
        }
        
        return false;
    }

    private void queuePendingRequest(int meetingId, int participantId, int topicId, CompletableFuture<Boolean> future) {
        String key = meetingId + ":" + participantId;
        waitingRequests.computeIfAbsent(key, k -> new ConcurrentLinkedQueue<>())
                     .offer(new PendingTopicRequest(meetingId, participantId, topicId, future));
    }

    /**
     * notify that a meeting has been opened and check if any pending requests can now be processed.
     */
    public void notifyMeetingOpened(int meetingId) {
        synchronized (notificationLock) {
            System.out.println("[FastTopicManager notifyMeetingOpened()] Meeting " + meetingId + " opened, checking pending requests");
            processPendingRequestsForMeeting(meetingId);
        }
    }

    public void notifyParticipantAdded(int meetingId, int participantId) {
        synchronized (notificationLock) {
            System.out.println("[FastTopicManager notifyParticipantAdded()] Participant " + participantId + " added to meeting " + meetingId + ", checking pending requests");
            processPendingRequestsForParticipant(meetingId, participantId);
        }
    }

    public void notifyMeetingClosed(int meetingId) {
        synchronized (notificationLock) {
            System.out.println("[FastTopicManager notifyMeetingClosed()] Meeting " + meetingId + " closed, processing pending requests");
            processPendingRequestsForMeeting(meetingId);
        }
    }

    /**
     * process pending requests for all participants in a specific meeting
     */
    private void processPendingRequestsForMeeting(int meetingId) {
        for (String key : waitingRequests.keySet()) {
            String[] parts = key.split(":");
            int requestMeetingId = Integer.parseInt(parts[0]);

            if (requestMeetingId == meetingId) {
                ConcurrentLinkedQueue<PendingTopicRequest> queue = waitingRequests.get(key);
                if (queue != null) {
                    processPendingRequestsInQueue(queue);
                    if (queue.isEmpty()) {
                        waitingRequests.remove(key);
                    }
                }
            }
        }
    }

    /**
     * process pending requests for a specific participant in a specific meeting
     */
    private void processPendingRequestsForParticipant(int meetingId, int participantId) {
        String key = meetingId + ":" + participantId;
        ConcurrentLinkedQueue<PendingTopicRequest> queue = waitingRequests.get(key);
        
        if (queue != null) {
            processPendingRequestsInQueue(queue);
            if (queue.isEmpty()) {
                waitingRequests.remove(key);
            }
        }
    }

    private void processPendingRequestsInQueue(ConcurrentLinkedQueue<PendingTopicRequest> queue) {
        // this serves to collect requests that still can't be executed to put them back
        ConcurrentLinkedQueue<PendingTopicRequest> stillPending = new ConcurrentLinkedQueue<>();
        
        PendingTopicRequest request;
        while ((request = queue.poll()) != null) {
            final PendingTopicRequest finalRequest = request;
            
            synchronized (meetingManager) {
                if (canExecuteTopicOperation(request.meetingId, request.participantId)) {
                    executorService.submit(() -> {
                        try {
                            System.out.println("[FastTopicManager processPendingRequestsInQueue()] Executing queued topic operation: meetingId=" + finalRequest.meetingId + ", participantId=" + finalRequest.participantId + ", topicId=" + finalRequest.topicId);
                            if (participantHasHigherTopic(finalRequest.meetingId, finalRequest.participantId, finalRequest.topicId)) {
                                finalRequest.future.complete(false); // participant already has higher topic, operation fails
                                return;
                            }
                            boolean result = meetingManager.setTopic(finalRequest.meetingId, finalRequest.participantId, finalRequest.topicId);
                            finalRequest.future.complete(result);
                        } catch (Exception e) {
                            finalRequest.future.completeExceptionally(e);
                        }
                    });
                } else {
                    System.out.println("[FastTopicManager processPendingRequestsInQueue()] Still cannot execute queued topic operation, keeping in queue: meetingId=" + request.meetingId + ", participantId=" + request.participantId + ", topicId=" + request.topicId);
                    stillPending.offer(request);
                }
            }
        }
        
        // put back requests that still can't be executed
        while (!stillPending.isEmpty()) {
            queue.offer(stillPending.poll());
        }
    }

    public void shutdown() {
        executorService.shutdown();
        
        // complete any remaining pending requests with false
        waitingRequests.values().forEach(queue -> {
            PendingTopicRequest request;
            while ((request = queue.poll()) != null) {
                request.future.complete(false);
            }
        });
    }
}