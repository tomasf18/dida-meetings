package didameetings.app.domain;

import didameetings.DidaMeetingsMainServiceGrpc;
import didameetings.DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub;
import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;
import didameetings.util.Command;
import didameetings.util.CommandProcessor;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

public class ClientContext {

  public static final int MAX_PARTICIPANTS = 10;
  private static final int ARGS_LENGTH = 4;
  private static final int CLIENT_ID_MINIMUM = 1;
  private static final int CLIENT_ID_MAXIMUM = 99;
  private final String[] args;
  private int meetingRange;
  private int participantRange;
  private int topicRange;
  private int clientId;
  private String host;
  private int port;
  private int numberOfServers;
  private boolean interactiveMode = true;
  private String[] targets;

  //private Random rnd;
  //private Map<Integer, Meeting> randomMeetings;
  private DidaMeetingsMainServiceStub[] asyncStubs;
  private ManagedChannel[] channels;
  private int sequence_number;
  private int responses_needed;
  public ClientContext(String[] args) {
    this.args = args;
  }

  public void setup(CommandProcessor<ClientContext> commandProcessor) {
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
    parseClientIdArg();
    parseHostArg();
    parsePortArg();
    parseScheduleArg();

    // Parse optional configurations
    parseOptionalArgs(commandProcessor);

    // Setup communication
    this.channels = new ManagedChannel[numberOfServers];
    this.asyncStubs = new DidaMeetingsMainServiceStub[numberOfServers];

    for (int i = 0; i < numberOfServers; i++) {
      this.channels[i] = ManagedChannelBuilder.forTarget(targets[i]).usePlaintext().build();
      this.asyncStubs[i] = DidaMeetingsMainServiceGrpc.newStub(this.channels[i]);
    }

    System.out.printf("""
        Client id = %d\t Connected to: %s:%d
        Meetings range = %d\t Participants range = %d\t Topics range = %d
        """, clientId, host, port, meetingRange, participantRange, topicRange);
  }

  public void terminate() {
    // TODO
  }

  private void parseHostArg() {
    this.host = args[ArgumentMap.HOST.ordinal()];
  }

  private void parsePortArg() {
    try {
      this.port = Integer.parseInt(args[ArgumentMap.PORT.ordinal()]);
      if (this.port < 1 || port > 65535) {
        throw new IllegalArgumentException("Invalid port number!");
      }
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Port must be an integer (1-65535)!");
    }
  }

  private void parseClientIdArg() {
    try {
      this.clientId = Integer.parseInt(args[ArgumentMap.CLIENT_ID.ordinal()]);
      if (this.clientId < CLIENT_ID_MINIMUM || this.clientId > CLIENT_ID_MAXIMUM) {
        throw new IllegalArgumentException("Client ID must be between 1 and 99!");
      }
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid client id!");
    }
  }

  private void parseScheduleArg() {
    Schedule s = ConfigurationScheduler.createSchedule(args[ArgumentMap.SCHEDULE.ordinal()].charAt(0));
    if (s == null) {
      throw new IllegalArgumentException("Invalid schedule option!");
    }

    this.numberOfServers = s.allparticipants().size();
  }

  private void parseOptionalArgs(CommandProcessor<ClientContext> commandProcessor) {
    int cursor = ARGS_LENGTH;

    while (cursor < args.length) {
      String[] config = args[cursor].split("=");
      String option = config[0];

      Command<ClientContext> nextCmd = commandProcessor.getCommandRegistry().get(option.replace("-", ""));
      nextCmd.execute(this, config);

      cursor++;
    }
  }

  public void setMeetingRange(int meetingRange) {
    this.meetingRange = meetingRange;
  }

  public void setParticipantRange(int participantRange) {
    this.participantRange = participantRange;
  }

  public void setTopicRange(int topicRange) {
    this.topicRange = topicRange;
  }

  public boolean getInteractiveMode() {
    return this.interactiveMode;
  }

  public void setInteractiveMode(boolean interactiveMode) {
    this.interactiveMode = interactiveMode;
  }

  enum ArgumentMap {CLIENT_ID, HOST, PORT, SCHEDULE}
}
