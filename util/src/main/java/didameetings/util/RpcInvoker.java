package didameetings.util;

import io.grpc.stub.StreamObserver;

@FunctionalInterface
public interface RpcInvoker<StubT, ReqT, RespT> {
  void invoke(StubT stub, ReqT request, StreamObserver<RespT> observer);
}

