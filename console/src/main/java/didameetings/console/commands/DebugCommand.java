package didameetings.console.commands;

import didameetings.DidaMeetingsMaster.DebugCrashRequest;
import didameetings.DidaMeetingsMaster.DebugReply;
import didameetings.DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceStub;
import didameetings.console.domain.ConsoleContext;
import didameetings.console.grpc.ConsoleService;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.GenericResponseCollector;

public class DebugCommand implements Command<ConsoleContext> {
  @Override
  public String id() {
    return "debug";
  }

  @Override
  public void execute(ConsoleContext ctx, String[] args) {
    if (args.length < 3) {
      throw new IllegalArgumentException("Missing arguments!");
    }

    try {
      int replica = Integer.parseInt(args[1]);
      String mode = args[1].toLowerCase();

      switch (mode) {
        case "freeze" -> freeze(ctx, replica);
        case "unfreeze" -> unFreeze(ctx, replica);
        case "slow-mode-on" -> slowModeOn(ctx, replica);
        case "slow-mode-off" -> slowModeOff(ctx, replica);
        case "crash" -> crash(ctx, replica);
        default -> throw new IllegalArgumentException("Invalid debug mode provided");
      }
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid replica id!");
    }
  }

  private void freeze(ConsoleContext ctx, int replica) {
    // TODO
  }

  private void unFreeze(ConsoleContext ctx, int replica) {
    // TODO
  }

  private void slowModeOn(ConsoleContext ctx, int replica) {
    // TODO
  }

  private void slowModeOff(ConsoleContext ctx, int replica) {
    // TODO
  }

  private void crash(ConsoleContext ctx, int replica) {
    ConsoleService service = ctx.getService();
    int requestId = ctx.getNextRequestId();

    DebugCrashRequest request = DebugCrashRequest.newBuilder()
        .setReqId(requestId)
        .build();

    GenericResponseCollector<DebugReply> collector = new GenericResponseCollector<>(1);
    CollectorStreamObserver<DebugReply> observer = new CollectorStreamObserver<>(collector);

    service.call(replica, request, DidaMeetingsMasterServiceStub::debugCrash, observer);

    collector.waitUntilDone();

    DebugReply reply = collector.getCollectedResponses().getFirst();
    boolean acknowledged = reply.getAck();

    System.out.println("Debug reply acknowledged: " + acknowledged);
  }
}
