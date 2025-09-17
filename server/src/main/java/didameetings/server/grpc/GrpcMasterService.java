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
