package didameetings.app.commands;

import didameetings.DidaMeetingsMain.OpenReply;
import didameetings.DidaMeetingsMain.OpenRequest;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.GenericResponseCollector;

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

    GenericResponseCollector<OpenReply> collector = new GenericResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      service.call(i, request, DidaMeetingsMainServiceStub::open, new CollectorStreamObserver<>(collector));
    }

    collector.waitForQuorum(ctx.getAppConfig().getResponsesNeeded());
    // collector.waitUntilDone(); ??? 
    ArrayList<OpenReply> replies = collector.getCollectedResponses();
    // if (replies.size() >= nServers && replies.getFirst().getResult()) {
    //   System.out.println("Opened meeting " + meetingId);
    // } else {
    //   System.out.println("Failed to open meeting " + meetingId);
    // }
    if (replies.size() >= ctx.getAppConfig().getResponsesNeeded() && replies.getFirst().getResult()) {
      System.out.println("Opened meeting " + meetingId);
    } else {
      System.out.println("Failed to open meeting " + meetingId);
    }
  }

  public void printUsage() {
    System.out.println("Usage: open <meetingId>");
  }
}