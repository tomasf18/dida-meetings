package didameetings.server.domain;

import didameetings.DidaMeetingsTopic.*;
import didameetings.configs.Schedule;
import didameetings.core.MeetingManager;
import didameetings.server.application.GrpcServerManagement;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.QuorumAwareResponseCollector;
import didameetings.util.TopicResponseCollector;
import didameetings.util.TopicResponseCollector.Result;
import didameetings.util.TopicResponseCollectorStreamObserver;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import io.grpc.Context;

/**
 * manages fast topic operations that bypass Paxos consensus
 * handles waiting for preconditions (meeting open and participant added) to be satisfied
 */
public class FastTopicManager {
    int replicaId;
    private final MeetingManager meetingManager;
    private final GrpcServerManagement communicator;
    private final Schedule schedule;
    private final ExecutorService executorService;
    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<PendingTopicRequest>> waitingRequests;
    private final Object notificationLock = new Object();
    private final Map<Integer, Map<Integer, Integer>> participantTopicsTable; // all (highest) topic commands executed: meetingId -> (participantId -> topicId)
    private final Object replicationLock = new Object(); // synchronizes replication operations
    private volatile long lastReplicationVersion = 0; // tracks replication state version

    public FastTopicManager(int replicaId, MeetingManager meetingManager, GrpcServerManagement communicator, Schedule schedule) {
        this.replicaId = replicaId;
        this.meetingManager = meetingManager;
        this.communicator = communicator;
        this.schedule = schedule;
        this.executorService = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "FastTopicManager-Worker");
            t.setDaemon(true);
            return t;
        });
        this.waitingRequests = new ConcurrentHashMap<>();
        this.participantTopicsTable = new ConcurrentHashMap<>();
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

    public static class TopicReplicationState {
        public final long version;
        public final Map<Integer, Map<Integer, Integer>> topicState;
        
        public TopicReplicationState(long version, Map<Integer, Map<Integer, Integer>> topicState) {
            this.version = version;
            this.topicState = topicState;
        }
    }

    private void updateParticipantTopicsTable(int meetingId, int participantId, int topicId) {
        participantTopicsTable.computeIfAbsent(meetingId, k -> new ConcurrentHashMap<>())
                            .put(participantId, topicId);
    }

    public CompletableFuture<Boolean> canExecuteTopicCommand(boolean localCanExecute, int meetingId, int participantId, int topicId, int currentBallot) {
        // only need to be sure that at least one replica received the necessary preconditions
        if (localCanExecute) { 
            System.out.println("[FastTopicManager canExecuteTopicCommand()] Local preconditions met, executing topic operation immediately: meetingId=" + meetingId + ", participantId=" + participantId + ", topicId=" + topicId);
            if (participantHasHigherTopic(meetingId, participantId, topicId)) {
                return CompletableFuture.completedFuture(false);    
            }
            boolean result = meetingManager.setTopic(meetingId, participantId, topicId);
            if (result) {
                updateParticipantTopicsTable(meetingId, participantId, topicId);
            }
            return CompletableFuture.completedFuture(result);
        } else {
            // need to ask other replicas
            System.out.println("[FastTopicManager canExecuteTopicCommand()] Local preconditions NOT met, querying other replicas: meetingId=" + meetingId + ", participantId=" + participantId + ", topicId=" + topicId);
        }
        
        CompletableFuture<Boolean> resultFuture = new CompletableFuture<>();
        executorService.submit(() -> {
            try {
                List<Integer> targets = schedule.allParticipantsInBallot(currentBallot);
                int majority = (!targets.isEmpty()) ? (targets.size() / 2) + 1 : 0; // wait only for majority, if one replica has already the preconditions, then it is fast enough to answer in the majority
                int totalResponsesExpected = Math.max(0, majority - 1); // exclude self since we already have our localCanExecute vote
                TopicResponseCollector collector = new TopicResponseCollector(totalResponsesExpected);

                CanExecuteTopicCommandRequest request = CanExecuteTopicCommandRequest.newBuilder()
                        .setMeetingId(meetingId)
                        .setParticipantId(participantId)
                        .build();

                // fork current context to decouple outbound RPC cancellation from inbound context
                Context ctxFork = Context.current().fork();

                for (int targetId : targets) {
                    if (targetId == this.replicaId) continue; // exclude self since we already have our localCanExecute vote

                    TopicResponseCollectorStreamObserver observer = new TopicResponseCollectorStreamObserver(collector);

                    try {
                        ctxFork.run(() -> {
                            try {
                                communicator.getTopicStub(targetId).canExecuteTopicCommand(request, observer);
                            } catch (Throwable rpcExc) {
                                observer.onError(rpcExc);
                            }
                        });
                    } catch (Throwable t) {
                        observer.onError(t);
                    }
                }

                Result resultFromOtherReplicas = collector.waitForResult();

                if (resultFromOtherReplicas == Result.ALLOWED_TO_EXECUTE_TOPIC) {
                    if (canExecuteTopicOperation(meetingId, participantId)) {
                        if (participantHasHigherTopic(meetingId, participantId, topicId)) {
                            resultFuture.complete(false);
                            return;
                        }
                        synchronized (meetingManager) {
                            boolean resultFromCommandExecution = meetingManager.setTopic(meetingId, participantId, topicId);
                            if (resultFromCommandExecution) {
                                updateParticipantTopicsTable(meetingId, participantId, topicId);
                            }
                            resultFuture.complete(resultFromCommandExecution);
                            return;
                        }
                    } else {
                        // at least one agreed but local preconditions missing -> schedule and return success immediately (eventually the topic will be executed)
                        scheduleFastTopic(meetingId, participantId, topicId);
                        resultFuture.complete(true);
                        return;
                    }
                } else {
                    // NACK from majority of servers or timeout -> deny immediately
                    System.out.println("[FastTopicManager canExecuteTopicCommand()] Denying topic because all responses are " + resultFromOtherReplicas);
                    resultFuture.complete(false);
                    return;
                }
            } catch (Throwable t) {
                resultFuture.completeExceptionally(t);
            }
        });

        return resultFuture;
    }


    // execute a fast topic operation - if preconditions are not met, wait asynchronously
    public CompletableFuture<Boolean> scheduleFastTopic(int meetingId, int participantId, int topicId) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        // submit to executor service for async processing
        executorService.submit(() -> {
            try {
                processTopicRequest(meetingId, participantId, topicId, future);
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });

        return future;
    }
    
    // process a topic request - if preconditions are met, execute immediately otherwise, queue the request for later processing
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
                if (result) {
                    // update participantTopicsTable: either new entry or update to higher topic
                    updateParticipantTopicsTable(meetingId, participantId, topicId);
                }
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
    
    // notify that a meeting has been opened and check if any pending requests can now be processed.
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

    // process pending requests for all participants in a specific meeting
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

    // process pending requests for a specific participant in a specific meeting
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
                            if (result) {
                                // update participantTopicsTable: either new entry or update to higher topic
                                participantTopicsTable.computeIfAbsent(finalRequest.meetingId, k -> new ConcurrentHashMap<>())
                                                      .put(finalRequest.participantId, finalRequest.topicId);
                            }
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

    public synchronized TopicReplicationState getReplicationTopicState() {
        synchronized (replicationLock) {
            // Create a deep copy to avoid concurrent modification
            Map<Integer, Map<Integer, Integer>> stateCopy = new ConcurrentHashMap<>();
            for (Map.Entry<Integer, Map<Integer, Integer>> meetingEntry : participantTopicsTable.entrySet()) {
                stateCopy.put(meetingEntry.getKey(), new ConcurrentHashMap<>(meetingEntry.getValue()));
            }
            return new TopicReplicationState(++lastReplicationVersion, stateCopy);
        }
    }

    public synchronized void mergeReceivedReplicationTopicState(TopicReplicationState receivedState) {
        synchronized (replicationLock) {
            System.out.println("[FastTopicManager mergeReplicationState()] Merging replication state version " + receivedState.version);
            
            for (Map.Entry<Integer, Map<Integer, Integer>> meetingEntry : receivedState.topicState.entrySet()) {
                int meetingId = meetingEntry.getKey();
                Map<Integer, Integer> receivedParticipants = meetingEntry.getValue();
                Map<Integer, Integer> currentParticipants = participantTopicsTable.computeIfAbsent(meetingId, k -> new ConcurrentHashMap<>());
                
                for (Map.Entry<Integer, Integer> participantEntry : receivedParticipants.entrySet()) {
                    int participantId = participantEntry.getKey();
                    int receivedTopicId = participantEntry.getValue();
                    
                    // update the topic for the participant only if the received topic is higher
                    int currentTopicId = currentParticipants.getOrDefault(participantId, -1);
                    if (receivedTopicId > currentTopicId) {
                        currentParticipants.put(participantId, receivedTopicId);
                        System.out.println("[FastTopicManager mergeReplicationState()] Updated topic for participant " + participantId + " in meeting " + meetingId + " to " + receivedTopicId);
                    }
                }
            }
            
            // apply the merged state to the actual meeting manager
            applyTopicState();

            // update version if received version is higher
            lastReplicationVersion = Math.max(lastReplicationVersion, receivedState.version);
        }
    }

    private void applyTopicState() {
        synchronized (meetingManager) {
            for (Map.Entry<Integer, Map<Integer, Integer>> meetingEntry : participantTopicsTable.entrySet()) {
                int meetingId = meetingEntry.getKey();
                Map<Integer, Integer> participants = meetingEntry.getValue();
                
                for (Map.Entry<Integer, Integer> participantEntry : participants.entrySet()) {
                    int participantId = participantEntry.getKey();
                    int topicId = participantEntry.getValue();

                    int currentTopic = meetingManager.getTopicFromParticipantInMeeting(meetingId, participantId);
                    if (topicId == currentTopic) {
                        continue; // already at this topic, skip (happens when topic doesn't get updated in mergeReceivedReplicationTopicState())
                    }

                    scheduleFastTopic(meetingId, participantId, topicId)
                    .thenAccept(result -> {
                        if (result) {
                            System.out.println("[FastTopicManager applyTopicState()] Applied topic " + topicId + " for participant " + participantId + " in meeting " + meetingId);
                        } else {
                            System.out.println("[FastTopicManager applyTopicState()] Failed to apply topic " + topicId + " for participant " + participantId + " in meeting " + meetingId);
                        }
                    });
                }
            }
        }
    }
    
    // small helper to schedule trigger on the manager's executor
    public void executorSubmitTrigger(int newBallot) {
        // run triggerTopicStateReplication asynchronously under manager executor
        executorService.submit(() -> triggerTopicStateReplication(newBallot));
    }

    public void triggerTopicStateReplication(int newBallot) {
        System.out.println("[FastTopicManager triggerTopicStateReplication()] Triggering topic state replication for participants in ballot " + newBallot);

        // take a snapshot of the state
        TopicReplicationState replicationState = getReplicationTopicState();

        // build the request
        List<MeetingParticipantTopicEntry> topicEntries = new ArrayList<>();
        Map<Integer, Map<Integer, Integer>> topicState = replicationState.topicState;
        for (Map.Entry<Integer, Map<Integer, Integer>> meetingEntry : topicState.entrySet()) {
            int meetingId = meetingEntry.getKey();
            Map<Integer, Integer> participantsAndRespectiveTopics = meetingEntry.getValue();
            for (Map.Entry<Integer, Integer> participantEntry : participantsAndRespectiveTopics.entrySet()) {
                int participantId = participantEntry.getKey();
                int topicId = participantEntry.getValue();
                MeetingParticipantTopicEntry topicEntry = MeetingParticipantTopicEntry.newBuilder()
                    .setMeetingId(meetingId)
                    .setParticipantId(participantId)
                    .setTopic(topicId)
                    .build();
                topicEntries.add(topicEntry);
            }
        }

        TopicStateReplicationRequest request = TopicStateReplicationRequest.newBuilder()
            .setServerId(this.replicaId)
            .setVersion(replicationState.version)
            .addAllEntries(topicEntries)
            .build();

        List<Integer> allParticipantsInBallot = schedule.allParticipantsInBallot(newBallot);

        System.out.println("[FastTopicManager triggerTopicStateReplication()] Topic state replication will be sent to participants in ballot " + newBallot);

        QuorumAwareResponseCollector<TopicStateReplicationReply> topicStateCollector = new QuorumAwareResponseCollector<>(allParticipantsInBallot.size());

        // send the requests asynchronously (we cant run under the inbound gRPC context)
        for (int participantId : allParticipantsInBallot) {
            if (participantId == this.replicaId) continue; // skip self

            final int target = participantId;
            final TopicStateReplicationRequest reqCopy = request; // safe to reuse

            try {
                // run the outgoing RPC under the root context to avoid inheriting/propagating
                Context.ROOT.run(() -> {
                    try {
                        QuorumAwareCollectorStreamObserver<TopicStateReplicationReply> observer = new QuorumAwareCollectorStreamObserver<>(topicStateCollector, target);
                        communicator.getTopicStub(target)
                                .topicStateReplication(reqCopy, observer);
                    } catch (Throwable t) {
                        System.err.println("[FastTopicManager triggerTopicStateReplication()] Error sending replication to " + target + ": " + t);
                    }
                });
            } catch (Exception e) {
                System.err.println("[FastTopicManager triggerTopicStateReplication()] Unexpected exception: " + e);
            }
     
        }

        // pretty-print for debugging
        System.out.println("[FastTopicManager triggerTopicStateReplication()] Topic state replication sent to all participants in ballot " + newBallot + ":");
        System.out.println("| MeetingId | ParticipantId | TopicId |");
        System.out.println("|-----------|---------------|---------|");
        for (MeetingParticipantTopicEntry entry : topicEntries) {
            System.out.printf("| %9d | %13d | %7d |\n", entry.getMeetingId(), entry.getParticipantId(), entry.getTopic());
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