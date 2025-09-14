package didameetings.app.domain;

import java.util.Random;

import didameetings.util.CommandProcessor;

public class ClientContext {

    private Random random;
    private ClientMeetingManager clientMeetingManager;
    private GrpcClientManager grpcClientManager;
    private AppConfig appConfig;

    public ClientContext() {
    }

    public void setup(String[] args, CommandProcessor<ClientContext> commandProcessor) {
        this.appConfig = AppConfig.getInstance();
        appConfig.parseArgs(args, commandProcessor, this);

        this.grpcClientManager = new GrpcClientManager(appConfig.getHost(), appConfig.getPort(),
                appConfig.getNumberOfServers());
        this.grpcClientManager.setupCommunications();

        this.clientMeetingManager = new ClientMeetingManager(grpcClientManager.getAsyncStubs(),
                appConfig.getNumberOfServers(),
                appConfig.getClientId(), 0, (appConfig.getNumberOfServers() / 2) + 1);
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

    public void setMeetingRange(int meetingRange) {
        this.appConfig.setMeetingRange(meetingRange);
    }

    public void setParticipantRange(int participantRange) {
        this.appConfig.setParticipantRange(participantRange);
    }

    public void setTopicRange(int topicRange) {
        this.appConfig.setTopicRange(topicRange);
    }

    public void setInteractiveMode(boolean interactiveMode) {
        this.appConfig.setInteractiveMode(interactiveMode);
    }

    public boolean openMeeting(int meetingId) {
        return this.clientMeetingManager.open(meetingId);
    }

    public boolean closeMeeting(int meetingId) {
        return this.clientMeetingManager.close(meetingId);
    }

    public boolean associateParticipantWithTopic(int meetingId, int participantId, int topicId) {
        return this.clientMeetingManager.topic(meetingId, participantId, topicId);
    }

    public boolean addParticipantToMeeting(int meetingId, int participantId) {
        return this.clientMeetingManager.add(meetingId, participantId);
    }

    public void showMeetings() {
        this.clientMeetingManager.show();
    }

    public AppConfig getAppConfig() {
        return appConfig;
    }
}