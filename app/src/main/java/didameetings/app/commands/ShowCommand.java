package didameetings.app.commands;

import didameetings.DidaMeetingsMain.DumpReply;
import didameetings.DidaMeetingsMain.DumpRequest;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.QuorumAwareResponseCollector;

import java.util.ArrayList;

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

    QuorumAwareResponseCollector<DumpReply> collector = new QuorumAwareResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      int serverId = i;
      service.call(serverId, request, DidaMeetingsMainServiceStub::dump, new QuorumAwareCollectorStreamObserver<>(collector, serverId));
    }

    collector.waitForNumResponses(ctx.getAppConfig().getResponsesNeeded());
    ArrayList<DumpReply> responses = collector.getCollectedResponses();
    if (responses.size() >= ctx.getAppConfig().getResponsesNeeded() && responses.get(0).getResult()) {
      System.out.println("Dump requested successfully ");
    } else {
      System.out.println("Failed to request dump");
    }
  }

  @Override
  public void printUsage() {

  }
}