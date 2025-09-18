package didameetings.server.state;

import didameetings.server.application.CommandExecutor;
import didameetings.server.application.CommunicationManager;
import didameetings.server.domain.DidaMeetingsCommand;
import didameetings.server.domain.PaxosCoordinator;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.domain.RequestRecord;

public class MainLoop implements Runnable {
  private final ServerContext serverContext;
  private final CommandExecutor commandExecutor;
  private final PaxosCoordinator paxosCoordinator;
  private final Object freezeLock;

  private boolean has_work;
  private int next_log_entry;

  public MainLoop(ServerContext state, CommunicationManager communicator, Object freezeLock) {
    this.serverContext = state;
    this.has_work = false;
    this.next_log_entry = -1;
    this.commandExecutor = new CommandExecutor(this.serverContext.getMeetingManager(),
        this.serverContext.getMaxParticipants());
    this.paxosCoordinator = new PaxosCoordinator(this.serverContext, communicator);
    this.freezeLock = freezeLock;
  }

  public void run() {
    while (!Thread.currentThread().isInterrupted()) {
      this.next_log_entry++;
      this.processEntry(this.next_log_entry);
    }
    System.out.println("MainLoop stopped.");
  }

  public synchronized void wakeup() {
    this.has_work = true;
    notify();
  }

  public synchronized void processEntry(int entry_number) {

    PaxosInstance next_entry = this.serverContext.getPaxosLog().testAndSetEntry(entry_number);

    while (!next_entry.isDecided()) {
      paxosCoordinator.runPhases(entry_number, next_entry);

      if (!next_entry.isDecided()) {
        System.out.println("Entry not decided: waiting");
        this.has_work = false;
        while (!this.has_work) {
          try {
            wait();
          } catch (InterruptedException _) {
            System.out.println("MainLoop interrupted.");
          }
        }
      }
    }

    System.out.println("Log entry with number " + this.next_log_entry + " has been decided with command id = "
        + next_entry.getCommandId());
    RequestRecord request_record = this.serverContext.getReqHistory().getIfPending(next_entry.getCommandId());

    // if I receive the paxos decision before the request
    while (request_record == null) {
      System.out.println("Record not available!");
      try {
        wait();
      } catch (InterruptedException _) {
      }
      request_record = this.serverContext.getReqHistory().getIfPending(next_entry.getCommandId());
    }

    DidaMeetingsCommand command = request_record.getRequest();
    boolean result = false;

    synchronized (freezeLock) {
      while (this.serverContext.isFrozen()) {
        try {
          freezeLock.wait();
        } catch (InterruptedException _) {
        }
      }
    }
    result = commandExecutor.execute(command);

    // sending response
    System.out.println(
        "Setting response for command with id = " + next_entry.getCommandId() + " with result = " + result);
    request_record.setResponse(result);
    this.serverContext.getReqHistory().moveToProcessed(request_record.getId());
  }
}
