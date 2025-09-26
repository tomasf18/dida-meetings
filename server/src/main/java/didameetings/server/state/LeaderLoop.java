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
    RequestHistory requestHistory = this.serverContext.getReqHistory();
    
    while (!Thread.currentThread().isInterrupted()) {
      boolean shouldReturnToLeadershipCheck = false; // Reset flag at the beginning of each iteration
      
      if (!serverContext.amILeader()) {
        synchronized (serverContext) {
          try {
            serverContext.wait(); // releases monitor and waits
            continue;
          } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
          }
        }
      }
      
      System.out.println("[LeaderLoop] I'm the leader");
      int currentBallot = serverContext.getCurrentBallot();
      int quorumSize = this.serverContext.getSchedule().quorumSize(currentBallot);
      List<Integer> acceptors = this.serverContext.getSchedule().acceptors(currentBallot);
      PaxosCoordinator.MultiPhaseOneResult phaseOneResult = null;
      boolean phaseTwoSuccess = true;
      
      // If leader was just elected, run multi phase 1.
      // If we start all servers with newlyElected = false, we dont even need to check for the first leader ever
      // since it will be false we will never enter this block. Then once a configuration is changed, that will trigger
      // newlyElected -> true in that replica, this thread will wakeup and will assume leadership
      if (serverContext.isNewlyElected()) {
        phaseOneResult = paxosCoordinator.runMultiPhaseOne(currentBallot, acceptors, acceptors.size(), quorumSize);
        serverContext.setNewlyElected(false);
        
        if (phaseOneResult.isSuccess()) {
          // Execute Phase 2 for all instances that need it
          for (Map.Entry<Integer, Integer> entry : phaseOneResult.getPhaseTwoValues().entrySet()) {
            int instanceNumber = entry.getKey();
            int phaseTwoValue = entry.getValue();
            System.out.println("[LeaderLoop] Running Phase 2 for instance " + instanceNumber + " with value " + phaseTwoValue);
            phaseTwoSuccess = paxosCoordinator.runPhaseTwo(instanceNumber, currentBallot, phaseTwoValue, acceptors, acceptors.size(), quorumSize);
            if (!phaseTwoSuccess) {
              System.out.println("[LeaderLoop] Phase 2 for instance " + instanceNumber + " failed, leadership lost");
              break;
            }
          }
        } else {
          System.out.println("[LeaderLoop] MultiPhaseOne failed, leadership lost");
          shouldReturnToLeadershipCheck = true;
        }

        if (shouldReturnToLeadershipCheck) {
          // Continue to leadership check
          continue;
        }
      }


      // While there are request records, "dequeue" and send phase 2
      // dont even wait just dequeue as fast as possible and send it
      try {
        while (!Thread.currentThread().isInterrupted()) {
          this.debugMode.awaitUnfrozen();
          RequestRecord requestRecord;
          synchronized (requestHistory) {
            while ((requestHistory.getFirstPending()) == null) {
              requestHistory.wait();
            }
          }
          
          requestRecord = requestHistory.getFirstPending();
          int entryNumber = serverContext.getEntryNumber();

          phaseTwoSuccess = paxosCoordinator.runPhaseTwo(entryNumber, currentBallot, requestRecord.getId(), acceptors, acceptors.size(), quorumSize);
          if (!phaseTwoSuccess) {
            break;
          }
        }
      } catch (InterruptedException _) {
        Thread.currentThread().interrupt();
      }

    }
  }
}
