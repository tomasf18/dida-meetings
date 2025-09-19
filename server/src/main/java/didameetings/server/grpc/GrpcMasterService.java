package didameetings.server.grpc;

import didameetings.DidaMeetingsMaster.*;
import didameetings.server.state.MainLoop;
import didameetings.server.state.ServerContext;
import didameetings.DidaMeetingsMasterServiceGrpc;
import io.grpc.stub.StreamObserver;

public class GrpcMasterService extends DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceImplBase {
  private final ServerContext serverContext;
  private final MainLoop loop;

  public GrpcMasterService(ServerContext state, MainLoop loop) {
    this.serverContext = state;
    this.loop = loop;
  }

  @Override
  public void newBallot(NewBallotRequest request,
      StreamObserver<NewBallotReply> responseObserver) {
    System.out.println(request);

    int requestId = request.getReqId();
    int newBallot = request.getNewBallot();
    int completedBallot = request.getCompletedBallot();

    // for debug purposes
    System.out.println("Current ballot = " + this.serverContext.getCurrentBallot() + " new ballot = " + newBallot
        + " completed ballot = " + completedBallot);

    this.serverContext.setCompletedBallot(completedBallot);

    if (newBallot > this.serverContext.getCurrentBallot()) {
      this.serverContext.setCurrentBallot(newBallot);

      this.loop.wakeup();

      completedBallot = this.serverContext.waitForCompletedBallot(newBallot);
    } else {
      completedBallot = this.serverContext.getCompletedBallot();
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
    System.out.println(request);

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
    System.out.println(request);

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
    System.out.println(request);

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
