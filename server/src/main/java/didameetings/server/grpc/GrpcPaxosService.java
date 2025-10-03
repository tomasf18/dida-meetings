package didameetings.server.grpc;

import didameetings.DidaMeetingsPaxos.*;
import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.server.application.CommandExecutor;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.DidaMeetingsAction;
import didameetings.server.domain.DidaMeetingsCommand;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.domain.RequestRecord;
import didameetings.server.state.ServerContext;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import io.grpc.Context;
import io.grpc.stub.StreamObserver;

import java.util.List;
import java.util.ArrayList;

public class GrpcPaxosService extends DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceImplBase {
  private final ServerContext serverContext;
  private final GrpcServerManagement communicator;
  private final CommandExecutor commandExecutor;

  public GrpcPaxosService(ServerContext state, GrpcServerManagement communicator) {
    this.serverContext = state;
    this.communicator = communicator;
    this.commandExecutor = new CommandExecutor(this.serverContext.getMeetingManager(),
        this.serverContext.getMaxParticipants());
  }

  @Override
  public void multiPaxos(MultiPaxosRequest request, StreamObserver<MultiPaxosReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService, multiPaxos()] Entering multiPaxos()");
    System.out.println("[GrpcPaxosService, multiPaxos()] Received multi-paxos for ballot = " + request.getRequestBallot());
    serverContext.getDebugMode().slowModeSleep();
    this.serverContext.getDebugMode().awaitUnfrozen();

    int ballotFromProposer = request.getRequestBallot();
    int previousBallot = request.getPreviousBallot();
    boolean accepted = false;
    List<UndecidedEntry> entries = new ArrayList<>();
    
    if (ballotFromProposer >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      System.out.println("[GrpcPaxosService, multiPaxos()] Getting all undecided entries and setting their readBallot to " + ballotFromProposer);
      entries = getAllUndecidedEntriesForPreviousBallotAndSetReadBallot(previousBallot, ballotFromProposer);
      serverContext.setCurrentBallot(ballotFromProposer);
    }

    MultiPaxosReply.Builder responseBuilder = MultiPaxosReply.newBuilder()
        .setServerId(serverContext.getReplicaId())
        .setRequestBallot(ballotFromProposer)
        .setAccepted(accepted)
        .setMaxBallot(serverContext.getCurrentBallot())
        .addAllEntries(entries);

    MultiPaxosReply response = responseBuilder.build();
    System.out.println("[GrpcPaxosService, multiPaxos()] Sending MultiPaxosReply for previous ballot " + previousBallot + " with "
        + response.getEntriesCount() + " paxos entries: \n serverId=" + response.getServerId() + ", \n requestBallot="
        + response.getRequestBallot() + ", \n accepted=" + response.getAccepted() + ", \n maxBallot="
        + response.getMaxBallot());
    for (UndecidedEntry entry : response.getEntriesList()) {
      System.out.println("  - instance=" + entry.getInstance() + ", writeBallot=" + entry.getWriteBallot() + ", value=" + entry.getValue());
    }

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  private List<UndecidedEntry> getAllUndecidedEntriesForPreviousBallotAndSetReadBallot(int previousBallot, int ballotFromProposer) {
    ArrayList<UndecidedEntry> entries = new ArrayList<>();
    List<Integer> undecidedInstances = serverContext.getPaxosLog().getUndecidedInstancesUnderBallot(previousBallot);
    for (int instanceNumber : undecidedInstances) {
      PaxosInstance entry = serverContext.getPaxosLog().testAndSetEntry(instanceNumber, ballotFromProposer);
      entry.setReadBallot(ballotFromProposer);
      UndecidedEntry undecidedEntry = UndecidedEntry.newBuilder()
          .setInstance(instanceNumber)
          .setWriteBallot(entry.getWriteBallot())
          .setValue(entry.getCommandId())
          .build();
          entries.add(undecidedEntry);
    }
    return entries;
  }

  @Override
  public void phaseTwo(PhaseTwoRequest request,
      StreamObserver<PhaseTwoReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService, phaseTwo()] Entering phaseTwo()");
    System.out.println("[GrpcPaxosService, phaseTwo()] Received PhaseTwoRequest:");
    System.out.println("  instance=" + request.getInstance());
    System.out.println("  requestBallot=" + request.getRequestBallot());
    System.out.println("  value=" + request.getValue());
    serverContext.getDebugMode().slowModeSleep();
    this.serverContext.getDebugMode().awaitUnfrozen();

    int instance = request.getInstance();
    int ballot = request.getRequestBallot();
    int value = request.getValue();
    boolean accepted = false;
    int maxballot = Math.max(this.serverContext.getCurrentBallot(), ballot);
    
    PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance, ballot);

    if (entry.getReadBallot() < ballot) { // happens when this replica didn't had yet the accepted instances reported to leader by other replicas in phase1
      entry.setReadBallot(ballot);
    }

    if (ballot >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      entry.setCommandId(value);
      System.out.println("[GrpcPaxosService, phaseTwo()] Paxos acceptor for instance " + instance + " : setting writeBallot to " + ballot + " and value to " + value);
      entry.setWriteBallot(ballot);
      this.serverContext.setCurrentBallot(ballot);
    }

    PhaseTwoReply response = PhaseTwoReply.newBuilder()
        .setAccepted(accepted)
        .setInstance(instance)
        .setServerId(this.serverContext.getReplicaId())
        .setRequestBallot(ballot)
        .setMaxBallot(maxballot)
        .build();

    System.out.println("[GrpcPaxosService, phaseTwo()] Sending PhaseTwoReply: \n accepted=" + accepted
        + ", \n instance=" + instance + ", \n serverId=" + this.serverContext.getReplicaId() + ", \n requestBallot="
        + ballot + ", \n maxBallot=" + maxballot);

    responseObserver.onNext(response);
    responseObserver.onCompleted();

    // Notify learners
    if (accepted) {
      System.out.println("[GrpcPaxosService, phaseTwo()] Paxos acceptor notifying learners for entry " + instance + " with timestamp " + ballot);

      Context ctx = Context.current().fork();
      ctx.run(() -> {
        List<Integer> learners = this.serverContext.getSchedule().learners(ballot);
        int numberOfLearners = learners.size();

        LearnRequest learnRequest = LearnRequest.newBuilder()
            .setInstance(instance)
            .setValue(value)
            .setBallot(ballot)
            .build();

        System.out.println("[GrpcPaxosService, phaseTwo()] Prepared learn request: instance=" + instance + ", value="
            + value + ", ballot=" + ballot);

        GenericResponseCollector<LearnReply> learnCollector = new GenericResponseCollector<>(numberOfLearners);

        for (int i = 0; i < numberOfLearners; i++) {
          CollectorStreamObserver<LearnReply> learnObserver = new CollectorStreamObserver<>(learnCollector);
          communicator.getStub(learners.get(i)).learn(learnRequest, learnObserver);
        }
        System.out.println("[GrpcPaxosService, phaseTwo()] Learn request sent to all learners for instance = " + instance);
      });
    }
  }

  @Override
  public void learn(LearnRequest request,
      StreamObserver<LearnReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService, learn()] Entering learn()");
    System.out.println("[GrpcPaxosService, learn()] Received LearnRequest:");
    System.out.println("  instance=" + request.getInstance());
    System.out.println("  ballot=" + request.getBallot());
    System.out.println("  value=" + request.getValue());
    serverContext.getDebugMode().slowModeSleep();
    this.serverContext.getDebugMode().awaitUnfrozen();

    int instance = request.getInstance();
    int ballot = request.getBallot();
    int value = request.getValue();

    synchronized (this) {
      System.out.println("[GrpcPaxosService, learn()] Fetching Paxos instance entry for instance " + instance);
      PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance);

      this.serverContext.setCurrentBallot(ballot);

      System.out.println("ballot=" + ballot + " | entry accept ballot: " + entry.getAcceptBallot());
      if (ballot == entry.getAcceptBallot()) {
        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : ballot received is equal to the accepted ballot for this instance");
        entry.increaseAccepts();

        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : number of accepts " + entry.getAccepts());
        if (entry.getAccepts() == this.serverContext.getSchedule().quorumSize(ballot)) { // only run this code section once
          System.out.println("[GrpcPaxosService, learn()] Paxos learner: number of accepts reached quorum");
          this.serverContext.updateCompletedBallot(ballot);
          System.out.println("[GrpcPaxosService, learn()] Paxos learner: setting entry " + instance + " as decided");

          entry.setDecided(true);
          entry.setWriteBallot(ballot);

          boolean resultFromCommandExecution = true;

          if (valueIsNoOp(value)) {
            System.out.println("[GrpcPaxosService, learn()] Learned NO-OP command for instance " + instance); // no-op always succeeds
          } else {
            // Get the decided command (value is the commandId)
            RequestRecord requestRecord = this.serverContext.getReqHistory().getRequestRecord(value);

            // if I receive the paxos decision before the request (was in MainLoop)
            while (requestRecord == null) {
              System.out.println("[GrpcPaxosService, learn()] Pending request record for commandId=" + value + " not available, waiting...");
              try {
                synchronized (this.serverContext.getReqHistory()) {
                  this.serverContext.getReqHistory().wait();
                }
              } catch (InterruptedException _) {
                System.out.println("[GrpcPaxosService, learn()] Interrupted while waiting for request record.");
              }
              requestRecord = this.serverContext.getReqHistory().getRequestRecord(value);
            }

            // Execute command
            DidaMeetingsCommand command = requestRecord.getRequest();

            System.out.println("[GrpcPaxosService, learn()] Learned command for instance " + instance + " with id = " + value);
            
            // ensure sequential execution: wait for all previous instances to be executed first
            // waitForPreviousInstancesToComplete(instance);
            
            resultFromCommandExecution = commandExecutor.execute(command);
            // Set Response
            System.out.println("Setting response for command with id = " + value + " with resultFromCommandExecution = " + resultFromCommandExecution);
            requestRecord.setResponse(resultFromCommandExecution);
            this.serverContext.getReqHistory().moveToProcessed(value); 
            if (command.getAction() == DidaMeetingsAction.DUMP) {
              System.out.println(this.serverContext.getPaxosLog());
            }
          }
        } else if (entry.getAccepts() > this.serverContext.getSchedule().quorumSize(ballot)) {
          System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : number of accepts has already reached quorum before");
        } else {
          System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : number of accepts has NOT reached quorum yet");
        }
      } else if (ballot > entry.getAcceptBallot()) {
        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : ballot received is higher than what I have for this instance");
        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : redefining entry for instance " + instance + " to new ballot (" + ballot + ") and value (" + value + ") received");
        entry.setCommandId(value); // set in Paxos Log
        // entry.setReadBallot(ballot); // CANT BE DONE HERE
        entry.setAcceptBallot(ballot);
        entry.setNumberOfAccepts(1); // locally, as a replica, only I accepted so far
      }

      LearnReply response = LearnReply.newBuilder()
          .setInstance(instance)
          .setBallot(ballot)
          .build();

      System.out.println("\n[GrpcPaxosService, learn()] Sending LearnReply: \n instance=" + instance + ", \n ballot=" + ballot);

      responseObserver.onNext(response);
      responseObserver.onCompleted();
    }
  }

  private boolean valueIsNoOp(int value) {
    return value == -1;
  }

  private void waitForPreviousInstancesToComplete(int currentInstance) {
    if (currentInstance == 0) {
      return; // no previous instances to wait for
    }

    int previousInstanceIndex = currentInstance - 1;
    PaxosInstance previousInstance = this.serverContext.getPaxosLog().testAndSetEntry(previousInstanceIndex);
    
    while (!previousInstance.isDecided()) {
      System.out.println("[GrpcPaxosService, learn()] Waiting for previous instance " + previousInstanceIndex + " to be decided before executing current instance " + currentInstance);
      try {
        synchronized (previousInstance) {
          previousInstance.wait();
        }
      } catch (InterruptedException _) {
        System.out.println("[GrpcPaxosService, learn()] Interrupted while waiting for previous instance to be decided.");
      }
      previousInstance = this.serverContext.getPaxosLog().testAndSetEntry(previousInstanceIndex);
    }

    System.out.println("[GrpcPaxosService, learn()] Previous instance " + previousInstanceIndex + " is decided, proceeding with current instance " + currentInstance);

    int previousInstanceCommandId = previousInstance.getCommandId();

    RequestRecord previousRequestRecord = this.serverContext.getReqHistory().getRequestRecord(previousInstanceCommandId);
    if (previousRequestRecord != null) {
      System.out.println("[GrpcPaxosService, learn()] Waiting for previous instance " + previousInstanceIndex + " (commandId=" + previousInstanceCommandId + ") to complete before executing current instance " + currentInstance);
      previousRequestRecord.waitForResponse(); // This will block until the previous command is executed
      System.out.println("[GrpcPaxosService, learn()] Previous instance " + previousInstanceIndex + " completed, proceeding with current instance " + currentInstance);
    }
  }
}
