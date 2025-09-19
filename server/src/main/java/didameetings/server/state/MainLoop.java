package didameetings.server.state;

import didameetings.server.application.CommandExecutor;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.DidaMeetingsCommand;
import didameetings.server.domain.PaxosCoordinator;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.domain.RequestRecord;

public class MainLoop implements Runnable {
  private final ServerContext serverContext;
  private final CommandExecutor commandExecutor;
  private final PaxosCoordinator paxosCoordinator;
  private final DebugMode debugMode;

  private boolean hasWork;
  private int nextLogEntry;

  public MainLoop(ServerContext state, GrpcServerManagement communicator, DebugMode debugMode) {
    this.serverContext = state;
    this.hasWork = false;
    this.nextLogEntry = -1;
    this.commandExecutor = new CommandExecutor(this.serverContext.getMeetingManager(),
        this.serverContext.getMaxParticipants());
    this.paxosCoordinator = new PaxosCoordinator(this.serverContext, communicator);
    this.debugMode = debugMode;
  }

  public void run() {
    while (!Thread.currentThread().isInterrupted()) {
      this.nextLogEntry++;
      this.processEntry(this.nextLogEntry);
    }
    System.out.println("MainLoop stopped.");
  }

  public synchronized void wakeup() {
    this.hasWork = true;
    notify();
  }

  public synchronized void processEntry(int entryNumber) {

    PaxosInstance nextEntry = this.serverContext.getPaxosLog().testAndSetEntry(entryNumber);

    while (!nextEntry.isDecided()) {
      paxosCoordinator.runPhases(entryNumber, nextEntry);

      if (!nextEntry.isDecided()) {
        System.out.println("Entry not decided: waiting");
        this.hasWork = false;
        while (!this.hasWork) {
          try {
            wait();
          } catch (InterruptedException _) {
            System.out.println("MainLoop interrupted.");
          }
        }
      }
    }

    System.out.println("Log entry with number " + this.nextLogEntry + " has been decided with command id = "
        + nextEntry.getCommandId());
    RequestRecord requestRecord = this.serverContext.getReqHistory().getIfPending(nextEntry.getCommandId());

    // if I receive the paxos decision before the request
    while (requestRecord == null) {
      System.out.println("Record not available!");
      try {
        wait();
      } catch (InterruptedException _) {
      }
      requestRecord = this.serverContext.getReqHistory().getIfPending(nextEntry.getCommandId());
    }

    DidaMeetingsCommand command = requestRecord.getRequest();
    boolean result = false;

    this.debugMode.awaitUnfrozen();

    result = commandExecutor.execute(command);

    // sending response
    System.out.println(
        "Setting response for command with id = " + nextEntry.getCommandId() + " with result = " + result);
    requestRecord.setResponse(result);
    this.serverContext.getReqHistory().moveToProcessed(requestRecord.getId());
  }
}
