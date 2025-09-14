package didameetings.app.domain;

import didameetings.configs.ConfigurationScheduler;
import didameetings.configs.Schedule;
import didameetings.util.Command;
import didameetings.util.CommandProcessor;

public class AppConfig {

    enum ArgumentMap {
        CLIENT_ID, HOST, PORT, SCHEDULE
    }

    private static final int ARGS_LENGTH = 4;
    private static final int CLIENT_ID_MINIMUM = 1;
    private static final int CLIENT_ID_MAXIMUM = 99;

    // Meeting and participant ranges
    private int meetingIdsRangeForRandomLoopCommands;
    private int participantIdsRangeForRandomLoopCommands;
    private int topicIdsRangeForRandomLoopCommands;
    private int numIterations;
    private int maxSleepSeconds;

    // Networking and server config
    private String host;
    private int port;
    private int numberOfServers;
    private final Schedule schedule;

    // Client config
    private int clientId;
    private int sequenceNumber;
    private int responsesNeeded;
    private boolean interactiveMode;

    private String[] args;

    public AppConfig() {
        // Set sensible defaults
        this.meetingIdsRangeForRandomLoopCommands = 1000;
        this.participantIdsRangeForRandomLoopCommands = 1000;
        this.topicIdsRangeForRandomLoopCommands = 1000;
        this.numIterations = 20;
        this.maxSleepSeconds = 6;

        this.host = "localhost";
        this.port = 8080;
        this.numberOfServers = 6;
        this.schedule = ConfigurationScheduler.createSchedule('A');

        this.clientId = 1;
        this.sequenceNumber = 0;
        this.responsesNeeded = 1;
        this.interactiveMode = true;
    }

    private static class AppConfigHolder {
        private static final AppConfig INSTANCE = new AppConfig();
    }

    public static AppConfig getInstance() {
        return AppConfigHolder.INSTANCE;
    }

    public void parseArgs(String[] args, CommandProcessor<ClientContext> commandProcessor, ClientContext ctx) {
        this.args = args;

        // print arguments
        System.out.printf("Received %d arguments%n", args.length);
        for (int i = 0; i < args.length; i++) {
            System.out.printf("arg[%d] = %s%n", i, args[i]);
        }

        if (args.length < ARGS_LENGTH) {
            printUsage();
            return;
        }

        // Parse mandatory client arguments
        parseClientIdArg();
        parseHostArg();
        parsePortArg();
        parseScheduleArg();

        // Parse optional configurations
        parseOptionalArgs(commandProcessor, ctx);

        // print parameters
        printParameters();
        return;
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

        this.numberOfServers = s.allParticipants().size();
    }

    private void parseOptionalArgs(CommandProcessor<ClientContext> commandProcessor, ClientContext ctx) {
        int cursor = ARGS_LENGTH;

        while (cursor < args.length) {
            String[] config = args[cursor].split("=");
            String option = config[0];

            Command<ClientContext> nextCmd = commandProcessor.getCommandRegistry().get(option.replace("-", ""));
            nextCmd.execute(ctx, config);

            cursor++;
        }
    }

    private void printUsage() {
        System.out.println("Usage: <clientId> <host> <port> <schedule> [options]");
        System.out.println("Options:");
        System.out.println("  --mrange=<meetingrange>");
        System.out.println("  --prange=<participantrange>");
        System.out.println("  --trange=<topicrange>");
        System.out.println("  --random-mode=<iterations> (If this option is added, interactive mode is disabled)");
        System.out.println("  --sleep=<sleeprange>");
        System.out.println("  --help");
    }

    public void printParameters() {
        System.out.println("========== AppConfig Parameters ==========");
        System.out.println("Client ID: " + this.clientId);
        System.out.println("Server Host: " + this.host);
        System.out.println("Port: " + this.port);
        System.out.println("Schedule: " + this.schedule.getScheduleChar());
        System.out.println("Server Count: " + this.numberOfServers);
        System.out.println("Meeting Range: " + this.meetingIdsRangeForRandomLoopCommands);
        System.out.println("Participant Range: " + this.participantIdsRangeForRandomLoopCommands);
        System.out.println("Topic Range: " + this.topicIdsRangeForRandomLoopCommands);
        System.out.println("Max Sleep Seconds: " + this.maxSleepSeconds);
        System.out.println("Random Mode Iterations: " + this.numIterations);
        System.out.println("Interactive Mode: " + this.interactiveMode);
        System.out.println("==========================================");
    }

    // Getters and setters
    public int getMeetingRange() {
        return meetingIdsRangeForRandomLoopCommands;
    }

    public void setMeetingRange(int meetingIdsRangeForRandomLoopCommands) {
        this.meetingIdsRangeForRandomLoopCommands = meetingIdsRangeForRandomLoopCommands;
    }

    public int getParticipantRange() {
        return participantIdsRangeForRandomLoopCommands;
    }

    public void setParticipantRange(int participantIdsRangeForRandomLoopCommands) {
        this.participantIdsRangeForRandomLoopCommands = participantIdsRangeForRandomLoopCommands;
    }

    public int getTopicRange() {
        return topicIdsRangeForRandomLoopCommands;
    }

    public void setTopicRange(int topicIdsRangeForRandomLoopCommands) {
        this.topicIdsRangeForRandomLoopCommands = topicIdsRangeForRandomLoopCommands;
    }

    public int getNumIterations() {
        return numIterations;
    }

    public void setNumIterations(int numIterations) {
        this.numIterations = numIterations;
    }

    public int getMaxSleepSeconds() {
        return maxSleepSeconds;
    }

    public void setMaxSleepSeconds(int maxSleepSeconds) {
        this.maxSleepSeconds = maxSleepSeconds;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public int getNumberOfServers() {
        return numberOfServers;
    }

    public void setNumberOfServers(int numberOfServers) {
        this.numberOfServers = numberOfServers;
    }

    public int getClientId() {
        return clientId;
    }

    public void setClientId(int clientId) {
        this.clientId = clientId;
    }

    public int getSequenceNumber() {
        return sequenceNumber;
    }

    public void setSequenceNumber(int sequenceNumber) {
        this.sequenceNumber = sequenceNumber;
    }

    public int getResponsesNeeded() {
        return responsesNeeded;
    }

    public void setResponsesNeeded(int responsesNeeded) {
        this.responsesNeeded = responsesNeeded;
    }

    public boolean isInteractiveMode() {
        return interactiveMode;
    }

    public void setInteractiveMode(boolean interactiveMode) {
        this.interactiveMode = interactiveMode;
    }
}
