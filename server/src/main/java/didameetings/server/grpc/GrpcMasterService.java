package didameetings.server.grpc;

import didameetings.DidaMeetingsMaster.*;
import didameetings.server.state.LeaderLoop;
import didameetings.server.state.ServerContext;
import didameetings.DidaMeetingsMasterServiceGrpc;
import io.grpc.stub.StreamObserver;

public class GrpcMasterService extends DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceImplBase {
  private final ServerContext serverContext;
  private final LeaderLoop loop;

  public GrpcMasterService(ServerContext state, LeaderLoop loop) {
    this.serverContext = state;
    this.loop = loop;
  }

  @Override
  public void newBallot(NewBallotRequest request,
      StreamObserver<NewBallotReply> responseObserver) {
    System.out.println("\n[GrpcMasterService] Entering newBallot()");
    System.out.println("[GrpcMasterService] Received NewBallotRequest:");
    System.out.println("  reqId=" + request.getReqId());
    System.out.println("  newBallot=" + request.getNewBallot());
    System.out.println("  completedBallot=" + request.getCompletedBallot());

    int requestId = request.getReqId();
    int newBallot = request.getNewBallot();
    int completedBallot = request.getCompletedBallot(); // ignore until step 3

    // for debug purposes
    System.out.println("Current ballot = " + this.serverContext.getCurrentBallot() + " new ballot = " + newBallot
        + " completed ballot = " + completedBallot);

    this.serverContext.setCompletedBallot(completedBallot); // ignore until step 3

    if (newBallot > this.serverContext.getCurrentBallot()) {
      this.serverContext.setCurrentBallot(newBallot);
      this.serverContext.setNewlyElected(true);

      synchronized (this.loop) {
        this.loop.notify(); // wakes this replica up, it's time to try to become leader (the ballot may not correspond to this replica)
      }

      completedBallot = this.serverContext.waitForCompletedBallot(newBallot); // ignore until step 3
    } else {
      completedBallot = this.serverContext.getCompletedBallot(); // ignore until step 3
    }

    NewBallotReply response = NewBallotReply.newBuilder()
        .setReqId(requestId)
        .setCompletedBallot(completedBallot)
        .build();

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void debugCrash(DebugCrashRequest request,
      StreamObserver<DebugReply> responseObserver) {
    System.out.println("\n[GrpcMasterService] Entering debugCrash()");
    System.out.println("[GrpcMasterService] Received DebugCrashRequest:");
    System.out.println("  reqId=" + request.getReqId());

    int requestId = request.getReqId();
    boolean ack = true;
    Thread mainLoopHandle = serverContext.getMainLoopHandle();

    // Interrupt Main Loop thread
    if (mainLoopHandle != null && mainLoopHandle.isAlive()) {
      mainLoopHandle.interrupt();
    }

    DebugReply response = DebugReply.newBuilder()
        .setReqId(requestId)
        .setAck(ack)
        .build();

    responseObserver.onNext(response);
    responseObserver.onCompleted();

    try {
      Thread.sleep(1000); // give transport a moment to flush before crashing server
    } catch (InterruptedException _) {
    }

    // Abrupt crash: no shutdown hooks, no cleanup, awaitTermination never returns
    Runtime.getRuntime().halt(1);
  }

  @Override
  public void debugFreeze(DebugFreezeRequest request,
      StreamObserver<DebugReply> responseObserver) {
    System.out.println("\n[GrpcMasterService] Entering debugFreeze()");
    System.out.println("[GrpcMasterService] Received DebugFreezeRequest:");
    System.out.println("  reqId=" + request.getReqId());
    System.out.println("  state=" + request.getState());

    int requestId = request.getReqId();
    boolean debugModeEnabled = request.getState();
    boolean ack = true;

    if (debugModeEnabled)
      this.serverContext.getDebugMode().freeze();
    else
      this.serverContext.getDebugMode().unfreeze();

    DebugReply response = DebugReply.newBuilder()
        .setReqId(requestId)
        .setAck(ack)
        .build();

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void debugSlowMode(DebugSlowModeRequest request,
      StreamObserver<DebugReply> responseObserver) {
    serverContext.getDebugMode().unfreeze(); // ensure we are not frozen
    System.out.println("\n[GrpcMasterService] Entering debugSlowMode()");
    System.out.println("[GrpcMasterService] Received DebugSlowModeRequest:");
    System.out.println("  reqId=" + request.getReqId());
    System.out.println("  state=" + request.getState());

    int requestId = request.getReqId();
    boolean debugModeEnabled = request.getState();
    boolean ack = true;

    if (debugModeEnabled)
      this.serverContext.getDebugMode().enableSlowMode();
    else
      this.serverContext.getDebugMode().disableSlowMode();

    DebugReply response = DebugReply.newBuilder()
        .setReqId(requestId)
        .setAck(ack)
        .build();

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }
}
