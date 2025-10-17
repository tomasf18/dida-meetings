// package didameetings.server.state;

// import didameetings.server.application.CommandExecutor;
// import didameetings.server.application.GrpcServerManagement;
// import didameetings.server.domain.DidaMeetingsCommand;
// import didameetings.server.domain.PaxosCoordinator;
// import didameetings.server.domain.PaxosInstance;
// import didameetings.server.domain.RequestRecord;

// public class MainLoop implements Runnable {
//     private final ServerContext serverContext;
//     private final CommandExecutor commandExecutor;
//     private final PaxosCoordinator paxosCoordinator;
//     private final DebugMode debugMode;

//     private boolean hasWork;
//     private int nextLogEntry;

//     public MainLoop(ServerContext state, GrpcServerManagement communicator, DebugMode debugMode) {
//         this.serverContext = state;
//         this.hasWork = false;
//         this.nextLogEntry = -1;
//         this.commandExecutor = new CommandExecutor(this.serverContext.getMeetingManager(),
//                 this.serverContext.getMaxParticipants());
//         this.paxosCoordinator = new PaxosCoordinator(this.serverContext, communicator);
//         this.debugMode = debugMode;
//     }

//     public void run() {
//         while (!Thread.currentThread().isInterrupted()) {
//             System.out.println("\n[MainLoop] Entering run() - nextLogEntry=" + (this.nextLogEntry + 1));
//             this.nextLogEntry++;
//             this.processEntry(this.nextLogEntry);
//         }
//         System.out.println("[MainLoop] MainLoop stopped.");
//     }

//     public synchronized void wakeup() {
//         this.hasWork = true;
//         notify();
//     }

//     public synchronized void processEntry(int entryNumber) {
//         System.out.println("[MainLoop] processEntry(" + entryNumber + ") - Creating new Paxos Instance slot");
//         PaxosInstance nextEntry = this.serverContext.getPaxosLog().testAndSetEntry(entryNumber);

//         while (!nextEntry.isDecided()) {
//             this.nextLogEntry = paxosCoordinator.runPhases(entryNumber, nextEntry);
//             System.out.println("\n[MainLoop] Waiting for entry " + entryNumber + " to be decided");
//             if (!nextEntry.isDecided()) {
//                 System.out.println("[MainLoop] Entry " + entryNumber + " not decided: waiting");
//                 this.hasWork = false;
//                 while (!this.hasWork) {
//                     try {
//                         wait();
//                         System.out.println("\n[MainLoop] Woke up. Trying to runPhases() for Paxos instance " + entryNumber);
//                     } catch (InterruptedException _) {
//                         System.out.println("[MainLoop] Interrupted while waiting for entry " + entryNumber);
//                     }
//                 }
//             }
//         }

//         System.out.println("[MainLoop] Log entry " + this.nextLogEntry + " decided with commandId=" + nextEntry.getCommandId());
//         RequestRecord requestRecord = this.serverContext.getReqHistory().getIfPending(nextEntry.getCommandId());

//         // if I receive the paxos decision before the request
//         while (requestRecord == null) {
//             System.out.println("[MainLoop] Pending request record for commandId=" + nextEntry.getCommandId()
//                     + " not available, waiting...");
//             try {
//                 wait();
//             } catch (InterruptedException _) {
//                 System.out.println("[MainLoop] Interrupted while waiting for request record.");
//             }
//             requestRecord = this.serverContext.getReqHistory().getIfPending(nextEntry.getCommandId());
//         }

//         DidaMeetingsCommand command = requestRecord.getRequestRecord();
//         boolean result = false;

//         this.debugMode.awaitUnfrozen();

//         result = commandExecutor.execute(command);

//         // sending response
//         System.out.println(
//                 "Setting response for command with id = " + nextEntry.getCommandId() + " with result = " + result);
//         requestRecord.setResponse(result);
//         this.serverContext.getReqHistory().moveToProcessed(requestRecord.getId());
//     }
// }
