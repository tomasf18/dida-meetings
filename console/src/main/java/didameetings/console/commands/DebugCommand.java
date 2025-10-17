package didameetings.console.commands;

import didameetings.DidaMeetingsMaster.DebugCrashRequest;
import didameetings.DidaMeetingsMaster.DebugFreezeRequest;
import didameetings.DidaMeetingsMaster.DebugReply;
import didameetings.DidaMeetingsMaster.DebugSlowModeRequest;
import didameetings.DidaMeetingsMasterServiceGrpc.DidaMeetingsMasterServiceStub;
import didameetings.console.domain.ConsoleContext;
import didameetings.console.grpc.GrpcConsoleManager;
import didameetings.util.QuorumAwareCollectorStreamObserver;
import didameetings.util.Command;
import didameetings.util.QuorumAwareResponseCollector;

import java.util.ArrayList;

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
      int replica = Integer.parseInt(args[2]);
      String mode = args[1].toLowerCase();

      switch (mode) {
        case "freeze" -> freeze(ctx, replica, true);
        case "unfreeze" -> freeze(ctx, replica, false);
        case "slow-mode-on" -> slowMode(ctx, replica, true);
        case "slow-mode-off" -> slowMode(ctx, replica, false);
        case "crash" -> crash(ctx, replica);
        default -> throw new IllegalArgumentException("Invalid debug mode provided");
      }
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid replica id!");
    }
  }

  private void freeze(ConsoleContext ctx, int replica, boolean freeze) {
    GrpcConsoleManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();

    DebugFreezeRequest request = DebugFreezeRequest.newBuilder()
        .setReqId(requestId).setState(freeze)
        .build();

    QuorumAwareResponseCollector<DebugReply> collector = new QuorumAwareResponseCollector<>(1);
    QuorumAwareCollectorStreamObserver<DebugReply> observer = new QuorumAwareCollectorStreamObserver<>(collector, replica);

    service.call(replica, request, DidaMeetingsMasterServiceStub::debugFreeze, observer);

    collector.waitUntilDone();
    ArrayList<DebugReply> responses = collector.getCollectedResponses();
    if (!responses.isEmpty() && responses.getFirst().getAck()) {
      System.out.println("Debug operation acknowledged");
    } else {
      System.out.println("Debug operation not acknowledged");
    }
  }

  private void slowMode(ConsoleContext ctx, int replica, boolean on) {
    GrpcConsoleManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();

    DebugSlowModeRequest request = DebugSlowModeRequest.newBuilder().setReqId(requestId).setState(on).build();

    QuorumAwareResponseCollector<DebugReply> collector = new QuorumAwareResponseCollector<>(1);
    QuorumAwareCollectorStreamObserver<DebugReply> observer = new QuorumAwareCollectorStreamObserver<>(collector, replica);

    service.call(replica, request, DidaMeetingsMasterServiceStub::debugSlowMode, observer);

    collector.waitUntilDone();
    ArrayList<DebugReply> responses = collector.getCollectedResponses();
    
    if (!responses.isEmpty() && responses.getFirst().getAck()) {
      System.out.println("Debug operation acknowledged");
    } else {
      System.out.println("Debug operation not acknowledged");
    }
  }

  private void crash(ConsoleContext ctx, int replica) {
    GrpcConsoleManager service = ctx.getService();
    int requestId = ctx.getNextRequestId();

    DebugCrashRequest request = DebugCrashRequest.newBuilder()
        .setReqId(requestId)
        .build();

    QuorumAwareResponseCollector<DebugReply> collector = new QuorumAwareResponseCollector<>(1);
    QuorumAwareCollectorStreamObserver<DebugReply> observer = new QuorumAwareCollectorStreamObserver<>(collector, replica);

    service.call(replica, request, DidaMeetingsMasterServiceStub::debugCrash, observer);

    collector.waitUntilDone();
    ArrayList<DebugReply> responses = collector.getCollectedResponses();
    if (!responses.isEmpty() && responses.getFirst().getAck()) {
      System.out.println("Debug operation acknowledged");
    } else {
      System.out.println("Debug operation not acknowledged");
    }
  }

  @Override
  public void printUsage() {
    System.out.println("Usage: debug [mode: freeze | unfreeze | slow-mode-on | slow-mode-off | crash] <replica>");
  }
}
