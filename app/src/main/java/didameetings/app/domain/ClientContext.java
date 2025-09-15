package didameetings.app.domain;

import didameetings.util.CommandProcessor;

public class ClientContext {

  public static final int MAX_PARTICIPANTS = 10;
  private int sequenceNumber;

  private ClientMeetingManager clientMeetingManager;
  private GrpcClientManager grpcClientManager;
  private AppConfig appConfig;

  public ClientContext() {
  }

  public void setup(String[] args, CommandProcessor<ClientContext> commandProcessor) {
    this.appConfig = AppConfig.getInstance();
    appConfig.parseArgs(args, commandProcessor, this);

    this.grpcClientManager = new GrpcClientManager(appConfig.getNumberOfServers(),
        appConfig.getHost(), appConfig.getPort());
    this.grpcClientManager.initializeComms();

    this.clientMeetingManager = new ClientMeetingManager();

    this.sequenceNumber = 0;
  }

  public void terminate() {
    System.out.println("Closing channels...");
    this.grpcClientManager.terminateComms();
    System.out.println("Exiting...");
  }

  // Getters and setters

  public boolean isInteractiveMode() {
    return this.appConfig.isInteractiveMode();
  }

  public void setInteractiveMode(boolean interactiveMode) {
    this.appConfig.setInteractiveMode(interactiveMode);
  }

  public void setMeetingRange(int meetingRange) {
    this.appConfig.setMeetingRange(meetingRange);
  }

  public void setParticipantRange(int participantRange) {
    this.appConfig.setParticipantRange(participantRange);
  }

  public void setTopicRange(int topicRange) {
    this.appConfig.setTopicRange(topicRange);
  }

  public int getNumberOfServers() {
    return this.appConfig.getNumberOfServers();
  }

  public void setNumIterations(int numIterations) {
    this.appConfig.setNumIterations(numIterations);
  }

  public AppConfig getAppConfig() {
    return this.appConfig;
  }

  public GrpcClientManager getService() {
    return grpcClientManager;
  }

  public int getNextRequestId() {
    this.sequenceNumber++;
    return this.sequenceNumber * 100 + this.appConfig.getClientId();
  }
}