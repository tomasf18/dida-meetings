package didameetings.app.commands;

import didameetings.DidaMeetingsMain.OpenReply;
import didameetings.DidaMeetingsMain.OpenRequest;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.QuorumAwareResponseCollector;

import java.util.ArrayList;

public class OpenCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "open";
  }

  @Override
  public void execute(ClientContext ctx, String[] args) {
    if (args.length < 2) {
      throw new IllegalArgumentException("Missing arguments!");
    }

    int meetingId;

    try {
      meetingId = Integer.parseInt(args[1]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid meeting id!");
    }

    GrpcClientManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();
    int nServers = ctx.getNumberOfServers();

    OpenRequest request = OpenRequest.newBuilder()
        .setReqId(requestId)
        .setMeetingId(meetingId)
        .build();

    QuorumAwareResponseCollector<OpenReply> collector = new QuorumAwareResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      int serverId = i;
      service.call(serverId, request, DidaMeetingsMainServiceStub::open, new QuorumAwareCollectorStreamObserver<>(collector, serverId));
    }

    collector.waitForNumResponses(ctx.getAppConfig().getResponsesNeeded());
    ArrayList<OpenReply> replies = collector.getCollectedResponses();
    if (replies.size() >= ctx.getAppConfig().getResponsesNeeded() && replies.get(0).getResult()) {
      System.out.println("Opened meeting " + meetingId);
    } else {
      System.out.println("Failed to open meeting " + meetingId);
    }
  }

  public void printUsage() {
    System.out.println("Usage: open <meetingId>");
  }
}