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
  public void multiPaxos(MultiPaxosRequest request,
      StreamObserver<MultiPaxosReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService, multiPaxos()] Entering multiPaxos()");
    System.out.println("[GrpcPaxosService, multiPaxos()] Received multi-paxos for ballot = " + request.getRequestBallot());
    serverContext.getDebugMode().slowModeSleep();

    int ballotFromProposer = request.getRequestBallot();
    boolean accepted = false;
    List<UndecidedEntry> entries = new ArrayList<>();
    
    if (ballotFromProposer >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      entries = getAllUndecidedEntrysAndSetReadBallot(ballotFromProposer);
      serverContext.setCurrentBallot(ballotFromProposer);
      // int paxosLogLength = serverContext.getPaxosLog().length();
      // for (int i = this.serverContext.getEntryNumber(); i <= paxosLogLength; i++) {
      //   serverContext.getPaxosLog().testAndSetEntry(i, ballotFromProposer); // setRead to infinity
      // }
    }

    MultiPaxosReply.Builder responseBuilder = MultiPaxosReply.newBuilder()
        .setServerId(serverContext.getReplicaId())
        .setRequestBallot(ballotFromProposer)
        .setAccepted(accepted)
        .setMaxBallot(serverContext.getCurrentBallot())
        .addAllEntries(entries);

    MultiPaxosReply response = responseBuilder.build();
    System.out.println("[GrpcPaxosService, multiPaxos()] Sending MultiPaxosReply with "
        + response.getEntriesCount() + " paxos entries: \n serverId=" + response.getServerId() + ", \n requestBallot="
        + response.getRequestBallot() + ", \n accepted=" + response.getAccepted() + ", \n maxBallot="
        + response.getMaxBallot());
    for (UndecidedEntry entry : response.getEntriesList()) {
      System.out.println("  - instance=" + entry.getInstance() + ", writeBallot=" + entry.getWriteBallot() + ", value=" + entry.getValue());
    }

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  private List<UndecidedEntry> getAllUndecidedEntrysAndSetReadBallot(int ballotFromProposer) {
    ArrayList<UndecidedEntry> entries = new ArrayList<>();
    List<Integer> undecidedInstances = serverContext.getPaxosLog().getUndecidedInstances();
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

  // @Override
  // public void phaseOne(PhaseOneRequest request,
  // StreamObserver<PhaseOneReply> responseObserver) {
  // System.out.println("\n[GrpcPaxosService] Entering phaseOne()");
  // System.out.println("[GrpcPaxosService] Received PhaseOneRequest:");
  // System.out.println(" instance=" + request.getInstance());
  // System.out.println(" requestBallot=" + request.getRequestBallot());
  // serverContext.getDebugMode().slowModeSleep();

  // int instance = request.getInstance();
  // int ballotFromProposer = request.getRequestBallot();
  // PaxosInstance entry =
  // this.serverContext.getPaxosLog().testAndSetEntry(instance,
  // ballotFromProposer);
  // boolean accepted = false;
  // int value = entry.getCommandId();
  // int writeBallot = entry.getWriteBallot(); // ballot of the value I have
  // accepted (-1 if I have not accepted any value yet)

  // if (ballotFromProposer >= this.serverContext.getCurrentBallot()) {
  // accepted = true;
  // this.serverContext.setCurrentBallot(ballotFromProposer);
  // entry.setReadBallot(ballotFromProposer);
  // }

  // int currentBallot = this.serverContext.getCurrentBallot();

  // PhaseOneReply response = PhaseOneReply.newBuilder()
  // .setInstance(instance)
  // .setServerId(this.serverContext.getReplicaId())
  // .setRequestBallot(ballotFromProposer)
  // .setAccepted(accepted)
  // .setValue(value)
  // .setValBallot(writeBallot)
  // .setMaxBallot(currentBallot)
  // .build();

  // System.out.println("[GrpcPaxosService] Sending PhaseOneReply: \n instance=" +
  // instance + ", \n serverId=" + this.serverContext.getReplicaId() + ", \n
  // requestBallot=" + ballotFromProposer + ", \n accepted=" + accepted + ", \n
  // value=" + value + ", \n valBallot=" + writeBallot + ", \n maxBallot=" +
  // currentBallot);

  // responseObserver.onNext(response);
  // responseObserver.onCompleted();
  // }

  @Override
  public void phaseTwo(PhaseTwoRequest request,
      StreamObserver<PhaseTwoReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService, phaseTwo()] Entering phaseTwo()");
    System.out.println("[GrpcPaxosService, phaseTwo()] Received PhaseTwoRequest:");
    System.out.println("  instance=" + request.getInstance());
    System.out.println("  requestBallot=" + request.getRequestBallot());
    System.out.println("  value=" + request.getValue());
    serverContext.getDebugMode().slowModeSleep();

    int instance = request.getInstance();
    int ballot = request.getRequestBallot();
    int value = request.getValue();
    boolean accepted = false;
    int maxballot = Math.max(this.serverContext.getCurrentBallot(), ballot);
    
    if (ballot >= this.serverContext.getCurrentBallot()) {
      PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance, ballot);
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

          boolean resultFromCommandExecution = true;

          if (valueIsNoOp(value)) {
            System.out.println("[GrpcPaxosService, learn()] Learned NO-OP command for instance " + instance); // no-op always succeeds
          } else {
            System.out.println("[GrpcPaxosService, learn()] Learned command for instance " + instance + " with id = " + value);
            // Get the decided command (value is the commandId)
            RequestRecord requestRecord = this.serverContext.getReqHistory().getRequestRecord(value);

            // if I receive the paxos decision before the request (was in MainLoop)
            while (requestRecord == null) {
              System.out.println("[GrpcPaxosService, learn()] Pending request record for commandId=" + value + " not available, waiting...");
              try {
                wait();
              } catch (InterruptedException _) {
                System.out.println("[GrpcPaxosService, learn()] Interrupted while waiting for request record.");
              }
              requestRecord = this.serverContext.getReqHistory().getRequestRecord(value);
            }

            // Execute command
            DidaMeetingsCommand command = requestRecord.getRequest();

            System.out.println("[GrpcPaxosService, learn()] Learned command for instance " + instance + " with id = " + value);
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
}
