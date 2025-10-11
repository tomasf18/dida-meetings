package didameetings.server.state;

import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;
import didameetings.core.MeetingManager;
import didameetings.core.TopicManager;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.domain.PaxosLog;

import java.util.concurrent.atomic.AtomicLong;

public class ServerContext {
    // Configuration
    int maxParticipants;
    int replicaId;
    Schedule schedule;

    // Core components
    MeetingManager meetingManager;
    TopicManager topicManager;
    AtomicLong topicClock;
    RequestHistory reqHistory;
    PaxosLog paxosLog;

    // Main Loop Thread Handle
    Thread mainLoopHandle;

    // Consensus state
    private int currentBallot;
    private int completedBallot;
    private boolean newlyElected;
    private int entryNumber;

    // Debug modes
    private DebugMode debugMode;

    public ServerContext(int replicaId, char schedule, int maxParticipants, DebugMode debugMode) {
        this.replicaId = replicaId;
        this.schedule = ConfigurationScheduler.createSchedule(schedule);
        this.maxParticipants = maxParticipants;

        this.topicManager = new TopicManager();
        this.topicClock = new AtomicLong();

        this.meetingManager = new MeetingManager();
        this.reqHistory = new RequestHistory();
        this.paxosLog = new PaxosLog();

        this.entryNumber = 0;
        this.currentBallot = 0;
        this.completedBallot = -1;
        this.newlyElected = false;

        this.debugMode = debugMode;
    }

    public void incrementEntryNumber() { this.entryNumber++; }

    public int getEntryNumber() { return this.entryNumber; }

    public void setEntryNumber(int entryNumber) { this.entryNumber = entryNumber; }

    public boolean amILeader() { return schedule.leader(currentBallot) == replicaId; }

    public int getMaxParticipants() {
        return this.maxParticipants;
    }

    public MeetingManager getMeetingManager() {
        return this.meetingManager;
    }

    public int getReplicaId() {
        return this.replicaId;
    }

    public Schedule getSchedule() {
        return this.schedule;
    }

    public void setMainLoopHandle(Thread mainLoopHandle) {
        this.mainLoopHandle = mainLoopHandle;
    }

    public Thread getMainLoopHandle() { return mainLoopHandle; }

    public synchronized RequestHistory getReqHistory() {
        return this.reqHistory;
    }

    public synchronized PaxosLog getPaxosLog() {
        return this.paxosLog;
    }

    public synchronized int getCurrentBallot() {
        return this.currentBallot;
    }

    public synchronized void setCurrentBallot(int ballot) {
        if (ballot > this.currentBallot)
            this.currentBallot = ballot;
    }

    public synchronized int getCompletedBallot() {
        return this.completedBallot;
    }

    public synchronized void setCompletedBallot(int ballot) {
        if (ballot > this.completedBallot) {
            this.completedBallot = ballot;
        }
        this.notifyAll();
    }

    public synchronized boolean isNewlyElected() { return this.newlyElected; }

    public synchronized void setNewlyElected(boolean newlyElected) { this.newlyElected = newlyElected; }

    /**
     * Looks through the Paxos log (a list of consensus decisions) and returns the
     * highest ballot number for which a decision has been made.
     * Stops and returns if it finds an undecided or null entry.
     * In short: Returns the largest ballot number that has been fully decided in
     * the log.
     */
    public int findMaxDecidedBallot() {
        int ballot = -1;
        int length = this.paxosLog.length();

        for (int i = 0; i < length; i++) {
            PaxosInstance entry = this.paxosLog.getEntry(i);
            if (entry == null)
                return ballot;
            if (!entry.isDecided())
                return ballot;
            else if (entry.getAcceptBallot() > ballot)
                ballot = entry.getAcceptBallot();

        }
        return ballot;
    }

    public synchronized void updateCompletedBallot(int ballot) {
        // WARNING: THIS ONLY WORKS FOR CONFIGURATIONS WHERE THERE IS NO NEED FOR
        // STATE-TRANSFER!!!!!
        // NEEDS TO BE UPDATE FOR THE PROJECT

        ballot = this.findMaxDecidedBallot();
        if (ballot > this.completedBallot) {
            this.completedBallot = ballot;
        }
        this.notifyAll();
    }

    public synchronized int waitForCompletedBallot(int ballot) {
        while (this.completedBallot < ballot) {
            try {
                System.out.println("[ServerContext] Waiting for completed ballot to reach " + ballot);
                wait();
            } catch (InterruptedException e) {
            }
        }
        System.out.println("[ServerContext] Woke up, completed ballot is now " + this.completedBallot);
        return this.completedBallot;
    }

    public DebugMode getDebugMode() {
        return this.debugMode;
    }

    public TopicManager getTopicManager() {
      return this.topicManager;
    }

    public long nextTopicClock() {
      return this.topicClock.incrementAndGet();
    }

    public void updateTopicClock(long received) {
      this.topicClock.updateAndGet(curr -> Math.max(curr, received) + 1);
    }
}
