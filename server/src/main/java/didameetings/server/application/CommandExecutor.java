package didameetings.server.application;

import didameetings.core.MeetingManager;
import didameetings.server.domain.DidaMeetingsCommand;
import didameetings.server.domain.PaxosLog;
import didameetings.server.domain.RequestRecord;

import java.util.concurrent.ConcurrentSkipListMap;

public class CommandExecutor implements Runnable {
    private final MeetingManager meetings;
    private final ConcurrentSkipListMap<Integer, RequestRecord> requests;
    private final PaxosLog paxosLog;
    private final int maxParticipants;
    private final Object lock;
    private int lastExecutedInstance;

    public CommandExecutor(MeetingManager meetings, int maxParticipants, PaxosLog paxosLog) {
        this.meetings = meetings;
        this.maxParticipants = maxParticipants;
        this.paxosLog = paxosLog;
        this.requests = new ConcurrentSkipListMap<>();
        this.lock = new Object();
        this.lastExecutedInstance = -1;

        startConsumerThread();
    }

    public void put(int instanceId, RequestRecord requestRecord) {
        requests.put(instanceId, requestRecord);
        synchronized (lock) {
            lock.notify();
        }
    }

    private void startConsumerThread() {
        Thread thread = new Thread(this::consumerLoop, "CommandExecutor-Worker");
        thread.start();
    }

    private void consumerLoop() {
        try {
            while (true) {
                int expectedInstance = lastExecutedInstance;
                RequestRecord request;

                synchronized (lock) {
                    while (true) {
                        expectedInstance = lastExecutedInstance + 1;
                        request = requests.remove(expectedInstance);
                        if (request != null) break;
                        lock.wait();
                    }
                }

                if (request.getId() == -1) {
                    System.out.println("[CommandExecutor] Ignoring NO-OP command for instance " + expectedInstance);
                    lastExecutedInstance = expectedInstance;
                    continue;
                }
                
                DidaMeetingsCommand command = request.getRequest();
                System.out.println("[CommandExecutor] Executing command for instance " + expectedInstance + " with command: " + command.getAction() + " (meetingId: " + command.getMeetingId() + ", participantId: " + command.getParticipantId() + ", topicId: " + command.getTopicId() + ")");
                boolean result = this.execute(command);

                request.setResponse(result);

                lastExecutedInstance = expectedInstance;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            System.out.println("Shutting down command executor worker");
        }
    }

    public boolean execute(DidaMeetingsCommand cmd) {
      return switch (cmd.getAction()) {
        case OPEN -> meetings.open(cmd.getMeetingId(), maxParticipants);
        case ADD -> meetings.addAndClose(cmd.getMeetingId(), cmd.getParticipantId());
        case TOPIC -> meetings.setTopic(cmd.getMeetingId(), cmd.getParticipantId(), cmd.getTopicId());
        case CLOSE -> meetings.close(cmd.getMeetingId());
        case DUMP -> {
          meetings.dump();
          System.out.println(paxosLog); // For debugging purposes
          yield true;
        }
        default -> false;
      };
    }

    @Override
    public void run() {

    }
}
