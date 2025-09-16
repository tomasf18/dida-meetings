package didameetings.server;

import didameetings.DidaMeetingsMaster.*;
import didameetings.DidaMeetingsMasterServiceGrpc;
import io.grpc.stub.StreamObserver;

public class DidaMeetingsMasterServiceImpl extends DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceImplBase {
  DidaMeetingsServerState serverState;

  public DidaMeetingsMasterServiceImpl(DidaMeetingsServerState state) {
    this.serverState = state;
  }

  @Override
  public void newBallot(NewBallotRequest request,
                        StreamObserver<NewBallotReply> responseObserver) {
    System.out.println(request);

    int requestId = request.getReqId();
    int newBallot = request.getNewBallot();
    int completedBallot = request.getCompletedBallot();

    // for debug purposes
    System.out.println("Current ballot = " + this.serverState.getCurrentBallot() + " new ballot = " + newBallot
        + " completed ballot = " + completedBallot);

    this.serverState.setCompletedBallot(completedBallot);

    if (newBallot > this.serverState.getCurrentBallot()) {
      this.serverState.setCurrentBallot(newBallot);

      this.serverState.main_loop.wakeup();

      completedBallot = this.serverState.waitForCompletedBallot(newBallot);
    } else {
      completedBallot = this.serverState.getCompletedBallot();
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

    // Close server: TODO

    DebugReply response = DebugReply.newBuilder()
        .setReqId(requestId)
        .setAck(ack)
        .build();

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void debugFreeze(DebugFreezeRequest request,
                          StreamObserver<DebugReply> responseObserver) {
    // TODO
  }

  // The server applies a random delay before it processees any request from the client or from other servers (except requests from the console)
  @Override
  public void debugSlowMode(DebugSlowModeRequest request,
                            StreamObserver<DebugReply> responseObserver) {
    // TODO
  }
}
