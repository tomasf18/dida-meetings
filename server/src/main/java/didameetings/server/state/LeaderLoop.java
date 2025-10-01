package didameetings.server.state;

import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.PaxosCoordinator;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.domain.RequestRecord;

import java.util.List;
import java.util.Map;

public class LeaderLoop implements Runnable {
  private final ServerContext serverContext;
  private final PaxosCoordinator paxosCoordinator;
  private final DebugMode debugMode;

  public LeaderLoop(ServerContext state, GrpcServerManagement communicator, DebugMode debugMode) {
    this.serverContext = state;
    this.paxosCoordinator = new PaxosCoordinator(this.serverContext, communicator);
    this.debugMode = debugMode;
  }

  @Override
  public void run() {
    while (!Thread.currentThread().isInterrupted()) {
      
      if (!waitForLeadership()) {
        continue;
      }
      
      LeadershipContext context = initializeLeadershipContext();
      boolean phaseTwoSuccess = true;
      
      // If leader was just elected, run multi phase 1.
      // If we start all servers with newlyElected = false, we dont even need to check for the first leader ever
      // since it will be false we will never enter this block. Then once a configuration is changed, that will trigger
      // newlyElected -> true in that replica, this thread will wakeup and will assume leadership
      if (serverContext.isNewlyElected()) {
        phaseTwoSuccess = handleNewlyElectedLeader(context);
        if (!phaseTwoSuccess) {
          continue;
        }
      }

      processRequestQueue(context);

    }
  }

  private boolean waitForLeadership() {
    if (!serverContext.amILeader()) {
      synchronized (serverContext) {
        try {
          serverContext.wait(); // releases monitor and waits
          return false;
        } catch (InterruptedException _) {
          Thread.currentThread().interrupt();
          return false;
        }
      }
    }
    return true;
  }

  private LeadershipContext initializeLeadershipContext() {
    System.out.println("[LeaderLoop] I'm the leader");
    int currentBallot = serverContext.getCurrentBallot();
    int quorumSize = this.serverContext.getSchedule().quorumSize(currentBallot);
    List<Integer> acceptors = this.serverContext.getSchedule().acceptors(currentBallot);
    return new LeadershipContext(currentBallot, quorumSize, acceptors);
  }

  private boolean handleNewlyElectedLeader(LeadershipContext context) {
    PaxosCoordinator.MultiPhaseOneResult phaseOneResult = paxosCoordinator.runMultiPhaseOne(context.currentBallot, context.acceptors, context.acceptors.size(), context.quorumSize);
    serverContext.setNewlyElected(false);
    
    if (phaseOneResult.isSuccess()) {
      return executePhasesTwoForInstances(phaseOneResult, context);
    } else {
      System.out.println("[LeaderLoop run()] MultiPhaseOne failed, leadership lost");
      return false;
    }
  }

  private boolean executePhasesTwoForInstances(PaxosCoordinator.MultiPhaseOneResult phaseOneResult, LeadershipContext context) {
    Map<Integer, RequestRecord> phaseTwoAcceptedValues = phaseOneResult.getPhaseTwoAcceptedValues();
    Map<Integer, RequestRecord> phaseTwoFreeToProposeValues = phaseOneResult.getPhaseTwoFreeToProposeValues();

    // First, propose all phase two accepted values
    if (!executePhaseTwoForValues(phaseTwoAcceptedValues, "accepted", context)) {
      return false;
    }

    // Only after all accepted values are successfully processed, handle free to propose values
    return executePhaseTwoForValues(phaseTwoFreeToProposeValues, "free to propose", context);
  }

  private boolean executePhaseTwoForValues(Map<Integer, RequestRecord> values, String valueType, LeadershipContext context) {
    System.out.println("[LeaderLoop run()] Processing " + values.size() + " " + valueType + " values");
    for (Map.Entry<Integer, RequestRecord> entry : values.entrySet()) {
      int instanceNumber = entry.getKey();
      RequestRecord phaseTwoReqRecord = entry.getValue();
      int phaseTwoValue = phaseTwoReqRecord.getId();
      System.out.println("[LeaderLoop run()] Running Phase 2 for instance " + instanceNumber + " with " + valueType + " value " + phaseTwoValue);
      boolean success = paxosCoordinator.runPhaseTwo(instanceNumber, context.currentBallot, phaseTwoValue, context.acceptors, context.acceptors.size(), context.quorumSize);
      if (!success) {
        System.out.println("[LeaderLoop run()] Phase 2 for instance " + instanceNumber + " failed, leadership lost");
        return false;
      }
    }
    return true;
  }

  private void processRequestQueue(LeadershipContext context) {
    try {
      while (!Thread.currentThread().isInterrupted()) {
        this.debugMode.awaitUnfrozen();
        RequestRecord requestRecord = waitForNextRequest();
        
        requestRecord.setBeingProcessed(true);
        int entryNumber = serverContext.getEntryNumber();
        PaxosInstance currentEntry = this.serverContext.getPaxosLog().testAndSetEntry(entryNumber, serverContext.getCurrentBallot()); // immediately create an undecided entry
        serverContext.incrementEntryNumber();

        boolean success = paxosCoordinator.runPhaseTwo(entryNumber, context.currentBallot, requestRecord.getId(), context.acceptors, context.acceptors.size(), context.quorumSize);
        if (!success) {
          break;
        }
      }
    } catch (InterruptedException _) {
      Thread.currentThread().interrupt();
    }
  }

  private RequestRecord waitForNextRequest() throws InterruptedException {
    RequestHistory requestHistory = this.serverContext.getReqHistory();
    synchronized (requestHistory) {
      while ((requestHistory.getFirstAvailablePending()) == null) {
        requestHistory.wait();
      }
    }
    return requestHistory.getFirstAvailablePending();
  }

  private static class LeadershipContext {
    final int currentBallot;
    final int quorumSize;
    final List<Integer> acceptors;

    LeadershipContext(int currentBallot, int quorumSize, List<Integer> acceptors) {
      this.currentBallot = currentBallot;
      this.quorumSize = quorumSize;
      this.acceptors = acceptors;
    }
  }
}
