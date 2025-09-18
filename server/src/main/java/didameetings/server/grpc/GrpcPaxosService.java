package didameetings.server.grpc;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.server.application.CommunicationManager;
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
  private final CommunicationManager communicator;

  public GrpcPaxosService(ServerContext state, MainLoop loop, CommunicationManager communicator) {
    this.serverContext = state;
    this.loop = loop;
    this.communicator = communicator;
  }

  @Override
  public void phaseOne(DidaMeetingsPaxos.PhaseOneRequest request,
                       StreamObserver<DidaMeetingsPaxos.PhaseOneReply> responseObserver) {
    // System.out.println("Receive phase1 request: \n" + request);
    serverContext.getDebugMode().slowModeSleep();

    int instance = request.getInstance();
    int ballot = request.getRequestBallot();
    PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance, ballot);
    boolean accepted = false;
    int value = entry.getCommandId();
    int valballot = entry.getWriteBallot();

    if (ballot >= this.serverContext.getCurrentBallot()) {
      accepted = true;
      this.serverContext.setCurrentBallot(ballot);
      entry.setReadBallot(ballot);
    }

    int maxballot = this.serverContext.getCurrentBallot();

    // System.out.println("Instance = " + instance + " ballot = " + ballot + "
    // current_ballot = " + this.ServerContext.getCurrentBallot() + " val = " + value
    // + " valballot = " + valballot + " maxballot = " + maxballot + " accepted = "
    // + accepted);

    DidaMeetingsPaxos.PhaseOneReply.Builder response_builder = DidaMeetingsPaxos.PhaseOneReply.newBuilder();
    response_builder.setInstance(instance);
    response_builder.setServerId(this.serverContext.getReplicaId());
    response_builder.setRequestBallot(ballot);
    response_builder.setAccepted(accepted);
    response_builder.setValue(value);
    response_builder.setValBallot(valballot);
    response_builder.setMaxBallot(maxballot);

    DidaMeetingsPaxos.PhaseOneReply response = response_builder.build();

    // System.out.println("Sending phase1 response: " + response);

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void phaseTwo(DidaMeetingsPaxos.PhaseTwoRequest request,
                       StreamObserver<DidaMeetingsPaxos.PhaseTwoReply> responseObserver) {
    // System.out.println ("Receive phase two request: \n" + request);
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

    DidaMeetingsPaxos.PhaseTwoReply.Builder response_builder = DidaMeetingsPaxos.PhaseTwoReply.newBuilder();
    response_builder.setAccepted(accepted);
    response_builder.setInstance(instance);
    response_builder.setServerId(this.serverContext.getReplicaId());
    response_builder.setRequestBallot(ballot);
    response_builder.setMaxBallot(maxballot);

    DidaMeetingsPaxos.PhaseTwoReply response = response_builder.build();

    // System.out.println("Sending phase2 response: " + response);

    responseObserver.onNext(response);
    responseObserver.onCompleted();

    // Notify learners
    if (accepted == true) {

      Context ctx = Context.current().fork();
      ctx.run(() -> {
        List<Integer> learners = this.serverContext.getSchedule().learners(ballot);
        int n_targets = learners.size();

        DidaMeetingsPaxos.LearnRequest.Builder learn_request_builder = DidaMeetingsPaxos.LearnRequest
            .newBuilder();
        learn_request_builder.setInstance(instance);
        learn_request_builder.setValue(value);
        learn_request_builder.setBallot(ballot);

        DidaMeetingsPaxos.LearnRequest learn_request = learn_request_builder.build();

        // System.out.println("Sending learn request: \n" + learn_request);

        System.out.println("Paxos acceptor: going to notify learners for entry " + instance + " with timestamp "
            + ballot + " request = " + learn_request);
        ArrayList<DidaMeetingsPaxos.LearnReply> learn_responses = new ArrayList<DidaMeetingsPaxos.LearnReply>();
        GenericResponseCollector<DidaMeetingsPaxos.LearnReply> learn_collector = new GenericResponseCollector<>(n_targets);
        ;
        for (int i = 0; i < n_targets; i++) {
          CollectorStreamObserver<DidaMeetingsPaxos.LearnReply> learn_observer = new CollectorStreamObserver<DidaMeetingsPaxos.LearnReply>(
              learn_collector);
          communicator.getStub(learners.get(i)).learn(learn_request, learn_observer);
        }
        // System.out.println("Learn request completed for instance = " + instance);
      });
    }

  }

  @Override
  public void learn(DidaMeetingsPaxos.LearnRequest request,
                    StreamObserver<DidaMeetingsPaxos.LearnReply> responseObserver) {
    // System.out.println("Receive learn request: \n" + request);
    serverContext.getDebugMode().slowModeSleep();

    int instance = request.getInstance();
    int ballot = request.getBallot();
    int value = request.getValue();

    synchronized (this) {
      PaxosInstance entry = this.serverContext.getPaxosLog().testAndSetEntry(instance);

      // System.out.println("Paxos learner: learnin entry " + instance + " with
      // timestamp " + ballot);

      this.serverContext.setCurrentBallot(ballot);

      if (ballot == entry.getAcceptBallot()) {
        entry.increaseAccepts();;
        System.out
            .println("Paxos learner for instance " + instance + " : number of accepts " + entry.getAccepts());
        if (entry.getAccepts() >= this.serverContext.getSchedule().quorumSize(ballot)) {
          System.out.println("Paxos learner: waking up the main loop");
          this.serverContext.updateCompletedBallot(ballot);
          entry.setDecided(true);;
          this.loop.wakeup();
        }
      } else if (ballot > entry.getAcceptBallot()) {
        System.out.println("Paxos learner for instance " + instance + " : resetting ");
        entry.setCommandId(value);
        entry.setAcceptBallot(ballot);;
        entry.setNAccepts(1);;
      }
    }

    DidaMeetingsPaxos.LearnReply.Builder response_builder = DidaMeetingsPaxos.LearnReply.newBuilder();
    response_builder.setInstance(instance);
    response_builder.setBallot(ballot);

    DidaMeetingsPaxos.LearnReply response = response_builder.build();

    // System.out.println("Sending learn response");

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

}
