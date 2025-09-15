package didameetings.server.grpc;

import didameetings.DidaMeetingsMaster.*;
import didameetings.server.state.MainLoop;
import didameetings.server.state.ServerState;
import didameetings.DidaMeetingsMasterServiceGrpc;
import io.grpc.stub.StreamObserver;

public class GrpcMasterService extends DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceImplBase {
  private final ServerState serverState;
  private final MainLoop loop;

  public GrpcMasterService(ServerState state, MainLoop loop) {
    this.serverState = state;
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
    System.out.println("Current ballot = " + this.serverState.getCurrentBallot() + " new ballot = " + newBallot
        + " completed ballot = " + completedBallot);

    this.serverState.setCompletedBallot(completedBallot);

    if (newBallot > this.serverState.getCurrentBallot()) {
      this.serverState.setCurrentBallot(newBallot);

      this.loop.wakeup();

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

  @Override
  public void debugSlowMode(DebugSlowModeRequest request,
                            StreamObserver<DebugReply> responseObserver) {
    // TODO
  }
}
