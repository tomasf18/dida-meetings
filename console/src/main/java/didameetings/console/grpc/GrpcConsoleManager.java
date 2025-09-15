package didameetings.console.grpc;

import didameetings.DidaMeetingsMasterServiceGrpc;
import didameetings.DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceStub;
import didameetings.util.RpcInvoker;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;

import java.util.stream.IntStream;

public class GrpcConsoleManager {
  private final ManagedChannel[] channels;
  private final DidaMeetingsMasterServiceStub[] asyncStubs;
  private final int numberOfServers;
  private final String[] targets;

  public GrpcConsoleManager(int numberOfServers, String host, int basePort) {
    this.numberOfServers = numberOfServers;
    this.channels = new ManagedChannel[numberOfServers];
    this.asyncStubs = new DidaMeetingsMasterServiceStub[numberOfServers];

    this.targets = IntStream.range(0, numberOfServers)
        .mapToObj(i -> host + ":" + +(basePort + i))
        .toArray(String[]::new);
  }

  public void initializeComms() {
    for (int i = 0; i < numberOfServers; i++) {
      this.channels[i] = ManagedChannelBuilder.forTarget(targets[i]).usePlaintext().build();
      this.asyncStubs[i] = DidaMeetingsMasterServiceGrpc.newStub(this.channels[i]);
    }
  }

  public void terminateComms() {
    for (int i = 0; i < numberOfServers; i++) {
      this.channels[i].shutdownNow();
    }
  }

  public <ReqT, RespT> void call(
      int target,
      ReqT request,
      RpcInvoker<DidaMeetingsMasterServiceStub, ReqT, RespT> invoker,
      StreamObserver<RespT> observer
  ) {
    if (target < 0 || target > this.targets.length) {
      throw new IllegalArgumentException("Target index out of range");
    }

    invoker.invoke(this.asyncStubs[target], request, observer);
  }
}
