package didameetings.console.domain;

import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;
import didameetings.console.grpc.GrpcConsoleManager;

public class ConsoleContext {

  private static final int ARGS_LENGTH = 3;
  private final String[] args;
  private int numberOfServers;
  private String host;
  private int basePort;
  private int lastBallot = -1;
  private int completedBallot = -1;
  private int sequenceNumber = 0;
  private GrpcConsoleManager grpcService;

  public ConsoleContext(String[] args) {
    this.args = args;
  }

  public void setup() {
    // Log received arguments
    System.out.printf("Received %d arguments%n", args.length);
    for (int i = 0; i < args.length; i++) {
      System.out.printf("arg[%d] = %s%n", i, args[i]);
    }

    // Verify number of arguments
    if (args.length < ARGS_LENGTH) {
      throw new IllegalArgumentException("Argument(s) missing!");
    }

    // Parse mandatory client arguments
    parseHostArg();
    parsePortArg();
    parseScheduleArg();

    grpcService = new GrpcConsoleManager(numberOfServers, host, basePort);
    grpcService.initializeComms();
  }

  public void terminate() {
    grpcService.terminateComms();
  }

  private void parseHostArg() {
    this.host = args[ArgumentMap.HOST.ordinal()];
  }

  private void parsePortArg() {
    try {
      this.basePort = Integer.parseInt(args[ArgumentMap.PORT.ordinal()]);
      if (this.basePort < 1 || this.basePort > 65535) {
        throw new IllegalArgumentException("Invalid port number!");
      }
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Port must be an integer (1-65535)!");
    }
  }

  private void parseScheduleArg() {
    Schedule s = ConfigurationScheduler.createSchedule(args[ArgumentMap.SCHEDULE.ordinal()].charAt(0));
    if (s == null) {
      throw new IllegalArgumentException("Invalid schedule option!");
    }

    this.numberOfServers = s.allParticipants().size();
  }

  public int getNextRequestId() {
    sequenceNumber++;
    return sequenceNumber * 100;
  }

  public int getLastBallot() {
    return this.lastBallot;
  }

  public void setLastBallot(int lastBallot) {
    this.lastBallot = lastBallot;
  }

  public int getCompletedBallot() {
    return this.completedBallot;
  }

  public void setCompletedBallot(int completedBallot) {
    this.completedBallot = completedBallot;
  }

  public GrpcConsoleManager getGrpcService() {
    return this.grpcService;
  }

  enum ArgumentMap {HOST, PORT, SCHEDULE}
}
