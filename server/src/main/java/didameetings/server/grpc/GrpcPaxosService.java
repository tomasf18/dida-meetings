package didameetings.server.grpc;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.server.application.GrpcServerManagement;
import didameetings.server.domain.PaxosInstance;
import didameetings.server.state.MainLoop;
import didameetings.server.state.ServerContext;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import io.grpc.Context;
import io.grpc.stub.StreamObserver;

import java.util.ArrayList;
import java.util.List;

public class GrpcPaxosService extends DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceImplBase {
  private final ServerContext serverContext;
  private final MainLoop loop;
  private final GrpcServerManagement communicator;

  public GrpcPaxosService(ServerContext state, MainLoop loop, GrpcServerManagement communicator) {
    this.serverContext = state;
    this.loop = loop;
    this.communicator = communicator;
  }

  @Override
  public void multiPaxos(DidaMeetingsPaxos.MultiPaxosRequest request,
      StreamObserver<DidaMeetingsPaxos.MultiPaxosReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService] Entering multi-paxos phaseOne");
    System.out.println("[GrpcPaxosService] Received multi-paxos for ballot = " + request.getRequestBallot());
    serverContext.getDebugMode().slowModeSleep();

    int ballotFromProposer = request.getRequestBallot();
    boolean accepted = false;

    if (ballotFromProposer >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      serverContext.setCurrentBallot(ballotFromProposer);   

      // set readBallot on all instances not yet decided
      for (int i = 0; i < serverContext.getPaxosLog().length(); i++) {
        PaxosInstance entry = serverContext.getPaxosLog().testAndSetEntry(i, ballotFromProposer);
        if (!entry.isDecided()) {
          entry.setReadBallot(ballotFromProposer);
        }
      }
    }

    DidaMeetingsPaxos.MultiPaxosReply.Builder responseBuilder = DidaMeetingsPaxos.MultiPaxosReply.newBuilder()
        .setServerId(serverContext.getReplicaId())
        .setRequestBallot(ballotFromProposer)
        .setAccepted(accepted)
        .setMaxBallot(serverContext.getCurrentBallot());

    // include all accepted values (instance, ballot, value)
    for (int i = 0; i < serverContext.getPaxosLog().length(); i++) {
      PaxosInstance entry = serverContext.getPaxosLog().getEntry(i);
      if (entry != null && entry.getCommandId() > -1) {
        DidaMeetingsPaxos.AcceptedValue av = DidaMeetingsPaxos.AcceptedValue.newBuilder()
            .setInstance(i)
            .setBallot(entry.getWriteBallot())
            .setValue(entry.getCommandId())
            .build();
        responseBuilder.addValues(av);
      }
    }

    DidaMeetingsPaxos.MultiPaxosReply response = responseBuilder.build();
    System.out.println("[GrpcPaxosService] Sending MultiPaxosReply with "
        + response.getValuesCount() + " accepted values");

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void phaseOne(DidaMeetingsPaxos.PhaseOneRequest request,
      StreamObserver<DidaMeetingsPaxos.PhaseOneReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService] Entering phaseOne()");
    System.out.println("[GrpcPaxosService] Received PhaseOneRequest:");
    System.out.println("  instance=" + request.getInstance());
    System.out.println("  requestBallot=" + request.getRequestBallot());
    serverContext.getDebugMode().slowModeSleep();

    int instance = request.getInstance();
    int ballotFromProposer = request.getRequestBallot();
    PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance, ballotFromProposer);
    boolean accepted = false;
    int value = entry.getCommandId();
    int writeBallot = entry.getWriteBallot(); // ballot of the value I have accepted (-1 if I have not accepted any value yet)

    if (ballotFromProposer >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      this.serverContext.setCurrentBallot(ballotFromProposer);
      entry.setReadBallot(ballotFromProposer);
    }

    int currentBallot = this.serverContext.getCurrentBallot();

    DidaMeetingsPaxos.PhaseOneReply.Builder responseBuilder = DidaMeetingsPaxos.PhaseOneReply.newBuilder();
    responseBuilder.setInstance(instance);
    responseBuilder.setServerId(this.serverContext.getReplicaId());
    responseBuilder.setRequestBallot(ballotFromProposer);
    responseBuilder.setAccepted(accepted);
    responseBuilder.setValue(value);
    responseBuilder.setValBallot(writeBallot);
    responseBuilder.setMaxBallot(currentBallot);

    DidaMeetingsPaxos.PhaseOneReply response = responseBuilder.build();

    System.out.println("[GrpcPaxosService] Sending PhaseOneReply: \n instance=" + instance + ", \n serverId=" + this.serverContext.getReplicaId() + ", \n requestBallot=" + ballotFromProposer + ", \n accepted=" + accepted + ", \n value=" + value + ", \n valBallot=" + writeBallot + ", \n maxBallot=" + currentBallot);

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void phaseTwo(DidaMeetingsPaxos.PhaseTwoRequest request,
      StreamObserver<DidaMeetingsPaxos.PhaseTwoReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService] Entering phaseTwo()");
    System.out.println("[GrpcPaxosService] Received PhaseTwoRequest:");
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

    DidaMeetingsPaxos.PhaseTwoReply.Builder responseBuilder = DidaMeetingsPaxos.PhaseTwoReply.newBuilder();
    responseBuilder.setAccepted(accepted);
    responseBuilder.setInstance(instance);
    responseBuilder.setServerId(this.serverContext.getReplicaId());
    responseBuilder.setRequestBallot(ballot);
    responseBuilder.setMaxBallot(maxballot);

    DidaMeetingsPaxos.PhaseTwoReply response = responseBuilder.build();

    System.out.println("[GrpcPaxosService] Sending PhaseTwoReply: \n accepted=" + accepted + ", \n instance=" + instance + ", \n serverId=" + this.serverContext.getReplicaId() + ", \n requestBallot=" + ballot + ", \n maxBallot=" + maxballot);

    responseObserver.onNext(response);
    responseObserver.onCompleted();

    // Notify learners
    if (accepted == true) {
      System.out.println("[GrpcPaxosService] Paxos acceptor notifying learners for entry " + instance + " with timestamp " + ballot);

      Context ctx = Context.current().fork();
      ctx.run(() -> {
        List<Integer> learners = this.serverContext.getSchedule().learners(ballot);
        int n_targets = learners.size();

        DidaMeetingsPaxos.LearnRequest.Builder learnRequestBuilder = DidaMeetingsPaxos.LearnRequest
            .newBuilder();
        learnRequestBuilder.setInstance(instance);
        learnRequestBuilder.setValue(value);
        learnRequestBuilder.setBallot(ballot);

        System.out.println("[GrpcPaxosService] Prepared learn request: instance=" + instance + ", value=" + value + ", ballot=" + ballot);

        DidaMeetingsPaxos.LearnRequest learnRequest = learnRequestBuilder.build();

        ArrayList<DidaMeetingsPaxos.LearnReply> learnResponses = new ArrayList<DidaMeetingsPaxos.LearnReply>();
        GenericResponseCollector<DidaMeetingsPaxos.LearnReply> learnCollector = new GenericResponseCollector<>(
            n_targets);

        for (int i = 0; i < n_targets; i++) {
          CollectorStreamObserver<DidaMeetingsPaxos.LearnReply> learnObserver = new CollectorStreamObserver<DidaMeetingsPaxos.LearnReply>(
              learnCollector);
          communicator.getStub(learners.get(i)).learn(learnRequest, learnObserver);
        }
        System.out.println("[GrpcPaxosService] Learn request completed for instance = " + instance);
      });
    }

  }

  @Override
  public void learn(DidaMeetingsPaxos.LearnRequest request,
      StreamObserver<DidaMeetingsPaxos.LearnReply> responseObserver) {
    System.out.println("\n[GrpcPaxosService] Entering learn()");
    System.out.println("[GrpcPaxosService] Received LearnRequest:");
    System.out.println("  instance=" + request.getInstance());
    System.out.println("  ballot=" + request.getBallot());
    System.out.println("  value=" + request.getValue());
    serverContext.getDebugMode().slowModeSleep();

    int instance = request.getInstance();
    int ballot = request.getBallot();
    int value = request.getValue();

    synchronized (this) {
      System.out.println("[GrpcPaxosService] Fetching Paxos instance entry for instance " + instance);
      PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance);

      this.serverContext.setCurrentBallot(ballot);

      if (ballot == entry.getAcceptBallot()) {
        System.out.println("[GrpcPaxosService] Paxos learner for instance " + instance + " : ballot matches");
        entry.increaseAccepts();

        System.out.println("[GrpcPaxosService] Paxos learner for instance " + instance + " : number of accepts " + entry.getAccepts());
        if (entry.getAccepts() >= this.serverContext.getSchedule().quorumSize(ballot)) {
          System.out.println("[GrpcPaxosService] Paxos learner: number of accepts reached quorum, waking up the main loop");
          this.serverContext.updateCompletedBallot(ballot);
          System.out.println("[GrpcPaxosService] Paxos learner: setting entry " + instance + " as decided");
          entry.setDecided(true);
          this.loop.wakeup();
        }
      } else if (ballot > entry.getAcceptBallot()) {
        System.out.println("[GrpcPaxosService] Paxos learner for instance " + instance + " : ballot received is higher than what I have for this instance");
        System.out.println("[GrpcPaxosService] Paxos learner for instance " + instance + " : redefining entry for instance " + instance + " to new ballot and value");
        entry.setCommandId(value);
        entry.setAcceptBallot(ballot);
        entry.setNumberOfAccepts(1);
      }
    }

    DidaMeetingsPaxos.LearnReply.Builder responseBuilder = DidaMeetingsPaxos.LearnReply.newBuilder();
    responseBuilder.setInstance(instance);
    responseBuilder.setBallot(ballot);

    DidaMeetingsPaxos.LearnReply response = responseBuilder.build();

    System.out.println("\n[GrpcPaxosService] Sending LearnReply: \n instance=" + instance + ", \n ballot=" + ballot);

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

}
