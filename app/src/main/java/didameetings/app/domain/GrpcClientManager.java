package didameetings.app.domain;

import didameetings.DidaMeetingsMainServiceGrpc;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.DidaMeetingsMasterServiceGrpc;
import didameetings.util.RpcInvoker;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;

import java.util.stream.IntStream;

public class GrpcClientManager {
  private final int numberOfServers;
  private final String[] targets;
  private final ManagedChannel[] channels;
  private final DidaMeetingsMainServiceStub[] asyncStubs;

  public GrpcClientManager(int numberOfServers, String host, int basePort) {
    this.numberOfServers = numberOfServers;
    this.channels = new ManagedChannel[numberOfServers];
    this.asyncStubs = new DidaMeetingsMainServiceStub[numberOfServers];

    this.targets = IntStream.range(0, numberOfServers)
        .mapToObj(i -> host + ":" + +(basePort + i))
        .toArray(String[]::new);
  }

  public void initializeComms() {
    for (int i = 0; i < numberOfServers; i++) {
      this.channels[i] = ManagedChannelBuilder.forTarget(targets[i]).usePlaintext().build();
      this.asyncStubs[i] = DidaMeetingsMainServiceGrpc.newStub(this.channels[i]);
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
      RpcInvoker<DidaMeetingsMainServiceStub, ReqT, RespT> invoker,
      StreamObserver<RespT> observer
  ) {
    if (target < 0 || target > this.targets.length) {
      throw new IllegalArgumentException("Target index out of range");
    }

    invoker.invoke(this.asyncStubs[target], request, observer);
  }

  public DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[] getAsyncStubs() {
    return asyncStubs;
  }
}