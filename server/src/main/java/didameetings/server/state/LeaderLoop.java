package didameetings.server.state;

import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.PaxosCoordinator;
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
      
      boolean lostLeadership = false;

      System.out.println("[LeaderLoop] I'm the leader");
      int currentBallot = serverContext.getCurrentBallot();
      int currentBallotQuorumSize = serverContext.getSchedule().quorumSize(currentBallot);
      List<Integer> currentBallotAcceptors = this.serverContext.getSchedule().acceptors(currentBallot);
      LeadershipContext leadershipContext = new LeadershipContext(currentBallot, currentBallotQuorumSize, currentBallotAcceptors);

      if (serverContext.isNewlyElected()) {
        for (int previousBallot = this.serverContext.getCurrentBallot() - 1; previousBallot >= this.serverContext.getCompletedBallot(); previousBallot--) {
          System.out.println("[LeaderLoop run()] Cleaning up undecided entries from previous ballot " + previousBallot);
          
          int previousBallotQuorumSize = serverContext.getSchedule().quorumSize(previousBallot);
          List<Integer> previousBallotAcceptors = this.serverContext.getSchedule().acceptors(previousBallot);
          leadershipContext.updatePreviousBallotContext(previousBallot, previousBallotQuorumSize, previousBallotAcceptors);

          boolean phaseTwoSuccess = true;
          
          phaseTwoSuccess = runPhasesForPreviousBallot(currentBallot, leadershipContext);
          if (!phaseTwoSuccess) {
            lostLeadership = true;
            break;
          }
        }
      }
      
      if (lostLeadership) {
        continue;
      }
      
      // if we reach here, we are still the leader and the previous phases were successful
      this.serverContext.setCompletedBallot(currentBallot);
      //this.notifyAll(); // answer to master with new completed ballot

      if (leadershipContext.lastPaxosInstanceNumber != -1) { // -1 means no instance reported by any acceptor, so I stick to what I had
        this.serverContext.setEntryNumber(leadershipContext.lastPaxosInstanceNumber + 1);
      } else {
        this.serverContext.setEntryNumber(this.serverContext.getPaxosLog().getLastInstanceNumber() + 1);
      }

      processRequestQueue(leadershipContext);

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

  private boolean runPhasesForPreviousBallot(int currentBallot, LeadershipContext leadershipContext) {
    PaxosCoordinator.MultiPhaseOneResult phaseOneResult = paxosCoordinator.runMultiPhaseOne(currentBallot, leadershipContext.previousBallot, leadershipContext.previousBallotAcceptors, leadershipContext.previousBallotQuorumSize);
    serverContext.setNewlyElected(false);
    leadershipContext.setLastPaxosInstanceNumber(Math.max(leadershipContext.lastPaxosInstanceNumber, phaseOneResult.getLastPaxosInstanceNumberFromAcceptors()));
    
    if (phaseOneResult.isSuccess()) {
      return executePhaseTwoForInstances(phaseOneResult, leadershipContext);
    } else {
      System.out.println("[LeaderLoop run()] MultiPhaseOne failed, leadership lost");
      return false;
    }
  }

  private boolean executePhaseTwoForInstances(PaxosCoordinator.MultiPhaseOneResult phaseOneResult, LeadershipContext leadershipContext) {
    Map<Integer, RequestRecord> phaseTwoAcceptedValues = phaseOneResult.getPhaseTwoAcceptedValues();
    Map<Integer, RequestRecord> phaseTwoFreeToProposeValues = phaseOneResult.getPhaseTwoFreeToProposeValues();

    // First, propose all phase two accepted values
    if (!executePhaseTwoForValues(phaseTwoAcceptedValues, "accepted", leadershipContext)) {
      return false;
    }

    // Only after all accepted values are successfully processed, handle free to propose values
    return executePhaseTwoForValues(phaseTwoFreeToProposeValues, "free to propose", leadershipContext);
  }

  private boolean executePhaseTwoForValues(Map<Integer, RequestRecord> values, String valueType, LeadershipContext leadershipContext) {
    System.out.println("[LeaderLoop run()] Processing " + values.size() + " " + valueType + " values");
    for (Map.Entry<Integer, RequestRecord> entry : values.entrySet()) {
      int instanceNumber = entry.getKey();
      RequestRecord phaseTwoReqRecord = entry.getValue();
      int phaseTwoValue = phaseTwoReqRecord.getId();
      System.out.println("[LeaderLoop run()] Running Phase 2 for instance " + instanceNumber + " with " + valueType + " value " + phaseTwoValue);
      boolean success = paxosCoordinator.runPhaseTwo(instanceNumber, leadershipContext.currentBallot, phaseTwoValue, leadershipContext.currentBallotAcceptors, leadershipContext.currentBallotQuorumSize);
      if (!success) {
        System.out.println("[LeaderLoop run()] Phase 2 for instance " + instanceNumber + " failed, leadership lost");
        return false;
      }
    }
    return true;
  }

  private void processRequestQueue(LeadershipContext leadershipContext) {
    try {
      while (!Thread.currentThread().isInterrupted()) {
        this.debugMode.awaitUnfrozen();
        RequestRecord requestRecord = waitForNextRequest();
        
        requestRecord.setBeingProcessed(true);
        int entryNumber = serverContext.getEntryNumber();
        this.serverContext.getPaxosLog().testAndSetEntry(entryNumber, serverContext.getCurrentBallot()); // immediately create an undecided entry
        serverContext.incrementEntryNumber();

        boolean success = paxosCoordinator.runPhaseTwo(entryNumber, leadershipContext.currentBallot, requestRecord.getId(), leadershipContext.currentBallotAcceptors, leadershipContext.currentBallotQuorumSize);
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
    final int currentBallotQuorumSize;
    final List<Integer> currentBallotAcceptors;
    int previousBallot;
    int previousBallotQuorumSize;
    List<Integer> previousBallotAcceptors;
    int lastPaxosInstanceNumber;

    LeadershipContext(int currentBallot, int currentBallotQuorumSize, List<Integer> currentBallotAcceptors) {
      this.currentBallot = currentBallot;
      this.currentBallotQuorumSize = currentBallotQuorumSize;
      this.currentBallotAcceptors = currentBallotAcceptors;
      this.lastPaxosInstanceNumber = -1;
    }

    void updatePreviousBallotContext(int previousBallot, int previousBallotQuorumSize, List<Integer> previousBallotAcceptors) {
      this.previousBallot = previousBallot;
      this.previousBallotQuorumSize = previousBallotQuorumSize;
      this.previousBallotAcceptors = previousBallotAcceptors;
    }

    void setLastPaxosInstanceNumber(int lastPaxosInstanceNumber) {
      this.lastPaxosInstanceNumber = lastPaxosInstanceNumber;
    }
  }
}
