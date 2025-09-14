package didameetings.app.commands;

import didameetings.DidaMeetingsMain.*;
import didameetings.DidaMeetingsMainServiceGrpc.*;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.GenericResponseCollector;

public class ShowCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "show";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    GrpcClientManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();
    int nServers = ctx.getNumberOfServers();

    DumpRequest request = DumpRequest.newBuilder()
        .setReqId(requestId)
        .build();

    GenericResponseCollector<DumpReply> collector = new GenericResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      service.call(i, request, DidaMeetingsMainServiceStub::dump, new CollectorStreamObserver<>(collector));
    }

    collector.waitUntilDone();
    DumpReply response = collector.getCollectedResponses().getFirst();
    if (response.getResult()) {
      System.out.println("Dump requested successfully ");
    } else {
      System.out.println("Failed to request dump");
    }
  }

  @Override
  public void printUsage() {

  }
}