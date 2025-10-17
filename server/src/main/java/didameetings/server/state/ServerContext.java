package didameetings.server.state;

import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;
import didameetings.core.MeetingManager;
import didameetings.server.domain.FastTopicManager;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.domain.PaxosLog;
import didameetings.server.application.GrpcServerManagement;

public class ServerContext {
    // configuration
    int maxParticipants;
    int replicaId;
    Schedule schedule;

    // core components
    MeetingManager meetingManager;
    RequestHistory reqHistory;
    PaxosLog paxosLog;
    FastTopicManager fastTopicManager;
    GrpcServerManagement communicator;

    // main Loop Thread Handle
    Thread mainLoopHandle;

    // consensus state
    private int currentBallot;
    private int completedBallot;
    private boolean newlyElected;
    private int entryNumber;

    // debug modes
    private DebugMode debugMode;

    public ServerContext(int replicaId, Schedule schedule, int maxParticipants, DebugMode debugMode, GrpcServerManagement communicator) {
        this.replicaId = replicaId;
        this.schedule = schedule;
        this.maxParticipants = maxParticipants;

        this.meetingManager = new MeetingManager();
        this.reqHistory = new RequestHistory();
        this.paxosLog = new PaxosLog();
        this.communicator = communicator;
        this.fastTopicManager = new FastTopicManager(this.replicaId,this.meetingManager, communicator, this.schedule);

        this.entryNumber = 0;
        this.currentBallot = 0;
        this.completedBallot = 0;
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

    public GrpcServerManagement getCommunicator() {
        return this.communicator;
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
        if (ballot > this.currentBallot) {
            this.currentBallot = ballot;
            // run replication async so we dont keep running under caller's gRPC context
            this.getFastTopicManager().executorSubmitTrigger(ballot);
        }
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

    public FastTopicManager getFastTopicManager() {
        return this.fastTopicManager;
    }

    public void shutdown() {
        if (this.fastTopicManager != null) {
            this.fastTopicManager.shutdown();
        }
    }
}
