package didameetings.server.application;

import didameetings.core.MeetingManager;
import didameetings.server.domain.DidaMeetingsCommand;
import didameetings.server.domain.FastTopicManager;
import didameetings.server.domain.PaxosLog;
import didameetings.server.domain.RequestRecord;

import java.util.concurrent.ConcurrentSkipListMap;

public class CommandExecutor implements Runnable {
    private final MeetingManager meetingManager;
    private final ConcurrentSkipListMap<Integer, RequestRecord> requests;
    private final PaxosLog paxosLog;
    private final int maxParticipants;
    private final FastTopicManager fastTopicManager;
    private final Object lock;
    private int lastExecutedInstance;

    public CommandExecutor(MeetingManager meetingManager, int maxParticipants, PaxosLog paxosLog, FastTopicManager fastTopicManager) {
        this.meetingManager = meetingManager;
        this.maxParticipants = maxParticipants;
        this.paxosLog = paxosLog;
        this.fastTopicManager = fastTopicManager;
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
                        System.out.println("[CommandExecutor] Preparing expected instance: " + expectedInstance);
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
      boolean result = switch (cmd.getAction()) {
        case OPEN -> {
          boolean openResult = meetingManager.open(cmd.getMeetingId(), maxParticipants);
          if (openResult && fastTopicManager != null) {
            fastTopicManager.notifyMeetingOpened(cmd.getMeetingId());
          }
          yield openResult;
        }
        case ADD -> {
          boolean addResult = meetingManager.addAndClose(cmd.getMeetingId(), cmd.getParticipantId());
          if (addResult && fastTopicManager != null) {
            fastTopicManager.notifyParticipantAdded(cmd.getMeetingId(), cmd.getParticipantId());
          }
          yield addResult;
        }
        case TOPIC -> meetingManager.setTopic(cmd.getMeetingId(), cmd.getParticipantId(), cmd.getTopicId());
        case CLOSE -> {
          boolean closeResult = meetingManager.close(cmd.getMeetingId());
          if (closeResult && fastTopicManager != null) {
            fastTopicManager.notifyMeetingClosed(cmd.getMeetingId());
          }
          yield closeResult;
        }
        case DUMP -> {
          meetingManager.dump();
          System.out.println(paxosLog); // for debugging purposes
          yield true;
        }
        default -> false;
      };
      return result;
    }

    @Override
    public void run() {

    }
}
