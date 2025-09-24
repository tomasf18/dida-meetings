package didameetings.server.state;

import didameetings.server.application.CommandExecutor;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.PaxosCoordinator;
import didameetings.server.domain.RequestRecord;

import java.util.List;

public class LeaderLoop implements Runnable {
  private final ServerContext serverContext;
  private final CommandExecutor commandExecutor;
  private final PaxosCoordinator paxosCoordinator;
  private final DebugMode debugMode;
  private int entryNumber;

  public LeaderLoop(ServerContext state, GrpcServerManagement communicator, DebugMode debugMode) {
    this.serverContext = state;
    this.commandExecutor = new CommandExecutor(this.serverContext.getMeetingManager(), this.serverContext.getMaxParticipants());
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
        try {
          wait();
          continue;
        } catch (InterruptedException _) {
        }
      }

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
        while (true) {
          RequestRecord record = requestHistory.getFirstPending();
          if (record == null) {
            requestHistory.wait();
            continue;
          }
          paxosCoordinator.runPhaseTwo(this.entryNumber, currentBallot, record.getId(), acceptors, acceptors.size(), quorumSize);
        }
      } catch (InterruptedException _) {}
    }
  }
}
