package didameetings.server.grpc;

import didameetings.DidaMeetingsPaxos.*;
import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.server.application.CommandExecutor;
import didameetings.server.application.GrpcServerManagement;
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
    System.out.println("\n[GrpcPaxosService, multiPaxos()] Entering multi-paxos phaseOne");
    System.out
        .println("[GrpcPaxosService, multiPaxos()] Received multi-paxos for ballot = " + request.getRequestBallot());
    serverContext.getDebugMode().slowModeSleep();

    int ballotFromProposer = request.getRequestBallot();
    List<Integer> proposerUndecidedInstances = request.getUnDecidedInstancesList();
    boolean accepted = false;
    ArrayList<Entry> entries = new ArrayList<>();

    // include all values (instance, write ballot, value)
    for (int i = 0; i < proposerUndecidedInstances.size(); i++) {
      int instanceNumber = proposerUndecidedInstances.get(i);
      PaxosInstance entry = serverContext.getPaxosLog().testAndSetEntry(instanceNumber, ballotFromProposer);
      Entry av = Entry.newBuilder()
          .setInstance(instanceNumber)
          .setIsDecided(entry.isDecided())
          .setWriteBallot(entry.getWriteBallot())
          .setValue(entry.getCommandId())
          .build();
      entries.add(av);
    }

    if (ballotFromProposer >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      serverContext.setCurrentBallot(ballotFromProposer);
      // set readBallot on all instances not yet decided
      for (int i = 0; i < proposerUndecidedInstances.size(); i++) {
        int instanceNumber = proposerUndecidedInstances.get(i);
        PaxosInstance entry = serverContext.getPaxosLog().testAndSetEntry(instanceNumber, ballotFromProposer);
        if (!entry.isDecided()) {
          entry.setReadBallot(ballotFromProposer);
        }
      }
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
    for (Entry entry : response.getEntriesList()) {
      System.out.println("  - instance=" + entry.getInstance() + ", writeBallot=" + entry.getWriteBallot() + ", value="
          + entry.getValue());
    }

    responseObserver.onNext(response);
    responseObserver.onCompleted();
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
    PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance);
    boolean accepted = false;
    int maxballot = ballot;

    if (ballot >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      entry.setCommandId(value);
      entry.setWriteBallot(ballot);
      this.serverContext.setCurrentBallot(ballot);
    } else
      maxballot = this.serverContext.getCurrentBallot();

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
      System.out.println("[GrpcPaxosService, phaseTwo()] Paxos acceptor notifying learners for entry " + instance
          + " with timestamp " + ballot);

      Context ctx = Context.current().fork();
      ctx.run(() -> {
        List<Integer> learners = this.serverContext.getSchedule().learners(ballot);
        int n_targets = learners.size();

        LearnRequest learnRequest = LearnRequest.newBuilder()
            .setInstance(instance)
            .setValue(value)
            .setBallot(ballot)
            .build();

        System.out.println("[GrpcPaxosService, phaseTwo()] Prepared learn request: instance=" + instance + ", value="
            + value + ", ballot=" + ballot);

        GenericResponseCollector<LearnReply> learnCollector = new GenericResponseCollector<>(n_targets);

        for (int i = 0; i < n_targets; i++) {
          CollectorStreamObserver<LearnReply> learnObserver = new CollectorStreamObserver<>(learnCollector);
          communicator.getStub(learners.get(i)).learn(learnRequest, learnObserver);
        }
        System.out.println("[GrpcPaxosService, phaseTwo()] Learn request completed for instance = " + instance);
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
        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : ballot matches");
        entry.increaseAccepts();

        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance
            + " : number of accepts " + entry.getAccepts());
        if (entry.getAccepts() >= this.serverContext.getSchedule().quorumSize(ballot) && !entry.isDecided()) {
          System.out.println(
              "[GrpcPaxosService, learn()] Paxos learner: number of accepts reached quorum, waking up the main loop");
          this.serverContext.updateCompletedBallot(ballot);
          System.out.println("[GrpcPaxosService, learn()] Paxos learner: setting entry " + instance + " as decided");

          entry.setDecided(true);

          boolean result = false;

          if (value != -1) { // isn't NO-OP
            // Get the decided command (value is the commandId)
            RequestRecord requestRecord = this.serverContext.getReqHistory().getRequestRecord(value);

            // if I receive the paxos decision before the request (was in MainLoop)
            while (requestRecord == null) {
              System.out.println("[GrpcPaxosService, learn()] Pending request record for commandId=" + value
                  + " not available, waiting...");
              try {
                wait();
              } catch (InterruptedException _) {
                System.out.println("[GrpcPaxosService, learn()] Interrupted while waiting for request record.");
              }
              requestRecord = this.serverContext.getReqHistory().getRequestRecord(value);
            }

            // Execute command
            DidaMeetingsCommand command = requestRecord.getRequest();

            System.out.println("[GrpcPaxosService, learn()] Learned command for instance " + instance + " with id = "
                + value);
            result = commandExecutor.execute(command);
            // Set Response
            System.out.println("Setting response for command with id = " + value + " with result = " + result);
            requestRecord.setResponse(result);
            this.serverContext.getReqHistory().moveToProcessed(value); 
          } else {
            System.out.println("[GrpcPaxosService, learn()] Learned NO-OP command for instance " + instance);
            result = true; // no-op always succeeds
          }

          if (instance == this.serverContext.getEntryNumber()) { // might be a past instance, e.g., when a leader runs phase 1
            System.out.println(
                "[GrpcPaxosService, learn()] Learned instance is the next expected one, incrementing entry number");
            this.serverContext.incrementEntryNumber();
          } else {
            System.out.println("[GrpcPaxosService, learn()] Learned instance is NOT the next expected one (expected="
                + this.serverContext.getEntryNumber() + "), NOT incrementing entry number");
          }
        } else {
          System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance + " : number of accepts has NOT reached quorum yet");
        }
      } else if (ballot > entry.getAcceptBallot()) {
        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance
            + " : ballot received is higher than what I have for this instance");
        System.out.println("[GrpcPaxosService, learn()] Paxos learner for instance " + instance
            + " : redefining entry for instance " + instance + " to new ballot and value");
        entry.setCommandId(value); // set in Paxos Log
        entry.setAcceptBallot(ballot);
        entry.setNumberOfAccepts(1);
      }

      LearnReply response = LearnReply.newBuilder()
          .setInstance(instance)
          .setBallot(ballot)
          .build();

      System.out.println(
          "\n[GrpcPaxosService, learn()] Sending LearnReply: \n instance=" + instance + ", \n ballot=" + ballot);

      responseObserver.onNext(response);
      responseObserver.onCompleted();
    }
  }
}
