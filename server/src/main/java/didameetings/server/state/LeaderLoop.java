package didameetings.server.state;

import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.PaxosCoordinator;
import didameetings.server.domain.RequestRecord;

import java.util.List;

public class LeaderLoop implements Runnable {
  private final ServerContext serverContext;
  private final PaxosCoordinator paxosCoordinator;
  private final DebugMode debugMode;
  private int entryNumber;

  public LeaderLoop(ServerContext state, GrpcServerManagement communicator, DebugMode debugMode) {
    this.serverContext = state;
    this.paxosCoordinator = new PaxosCoordinator(this.serverContext, communicator);
    this.debugMode = debugMode;
    this.entryNumber = 0;
  }

  @Override
  public void run() {
    int currentBallot = serverContext.getCurrentBallot();
    int quorumSize = this.serverContext.getSchedule().quorumSize(currentBallot);
    List<Integer> acceptors = this.serverContext.getSchedule().acceptors(currentBallot);
    RequestHistory requestHistory = this.serverContext.getReqHistory();

    while (!Thread.currentThread().isInterrupted()) {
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

      // If leader was just elected, run multi phase 1.
      // If we start all servers with newlyElected = false, we dont even need to check for the first leader ever
      // since it will be false we will never enter this block. Then once a configuration is changed, that will trigger
      // newlyElected -> true in that replica, this thread will wakeup and will assume leadership
      if (serverContext.isNewlyElected()) {
        this.entryNumber = paxosCoordinator.runMultiPhaseOne(currentBallot, acceptors, acceptors.size(), quorumSize);
        serverContext.setNewlyElected(false);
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

          // Process this immediately to avoid leader repeating the same command
          this.serverContext.getReqHistory().moveToProcessed(requestRecord.getId());

          paxosCoordinator.runPhaseTwo(this.entryNumber, currentBallot, requestRecord.getId(), acceptors, acceptors.size(), quorumSize);
          this.entryNumber++;
        }
      } catch (InterruptedException _) {
        Thread.currentThread().interrupt();
      }

    }
  }
}
