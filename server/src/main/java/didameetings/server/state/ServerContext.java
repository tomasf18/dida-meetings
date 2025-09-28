package didameetings.server.state;

import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;
import didameetings.core.MeetingManager;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.domain.PaxosLog;

public class ServerContext {
    // Configuration
    int maxParticipants;
    int replicaId;
    Schedule schedule;

    // Core components
    MeetingManager meetingManager;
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

        this.meetingManager = new MeetingManager();
        this.reqHistory = new RequestHistory();
        this.paxosLog = new PaxosLog();

        this.entryNumber = 0;
        this.currentBallot = 0;
        this.completedBallot = -1;
        this.newlyElected = replicaId == this.schedule.leader(0); // if I am the first leader, I am newly elected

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

    /** -> Ignore until step 3
     * Updates the server's record of the latest completed ballot by calling
     * findMaxDecidedBallot().
     * It ignores the input ballot and instead calls findMaxDecidedBallot() to get
     * the current highest decided ballot.
     * If the new ballot is higher than the previous, updates the record and
     * notifies waiting threads.
     * In short: Tracks the most recent ballot for which consensus has been reached
     * and wakes up any waiting processes.
     */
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
                wait();
            } catch (InterruptedException e) {
            }
        }
        return this.completedBallot;
    }

    public DebugMode getDebugMode() {
        return this.debugMode;
    }
}
