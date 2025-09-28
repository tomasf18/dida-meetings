package didameetings.app.commands;

import didameetings.DidaMeetingsMain.CloseReply;
import didameetings.DidaMeetingsMain.CloseRequest;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.app.domain.ClientContext;
import didameetings.app.domain.GrpcClientManager;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.GenericResponseCollector;

import java.util.ArrayList;

public class CloseCommand implements Command<ClientContext> {
  @Override
  public String id() {
    return "close";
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

    CloseRequest request = CloseRequest.newBuilder()
        .setReqId(requestId)
        .setMeetingId(meetingId)
        .build();

    GenericResponseCollector<CloseReply> collector = new GenericResponseCollector<>(nServers);

    for (int i = 0; i < nServers; i++) {
      service.call(i, request, DidaMeetingsMainServiceStub::close, new CollectorStreamObserver<>(collector));
    }

    collector.waitForQuorum(ctx.getAppConfig().getResponsesNeeded());
    // collector.waitUntilDone(); ??? 
    ArrayList<CloseReply> responses = collector.getCollectedResponses();
    // if (responses.size() >= nServers && responses.getFirst().getResult()) {
    //   System.out.println("Closed meeting " + meetingId);
    // } else {
    //   System.out.println("Failed to close meeting " + meetingId);
    // }
    if (responses.size() >= ctx.getAppConfig().getResponsesNeeded() && responses.getFirst().getResult()) {
      System.out.println("Closed meeting " + meetingId);
    } else {
      System.out.println("Failed to close meeting " + meetingId);
    }
  }

  public void printUsage() {
    System.out.println("Usage: close <meetingId>");
  }
}