package didameetings.app.commands;

import java.util.Enumeration;
import java.util.Hashtable;
import java.util.Map;
import java.util.Random;
import java.util.Iterator;

import didameetings.app.domain.ClientContext;
import didameetings.app.domain.ClientMeetingManager;
import didameetings.core.Meeting;
import didameetings.util.Command;

public class LoopCommand implements Command<ClientContext> {
    private Command<ClientContext> openCommand;
    private Command<ClientContext> closeCommand;
    private Command<ClientContext> addCommand;
    private Command<ClientContext> topicCommand;
    private Random random;
    
    final int ACTION_PROBABILITY_RANGE = 4;
    final int OPEN_THRESHOLD = 5;
    final int OPEN_TARGET = 10;

    private int effectiveFinalOperationsCount;
    private int topicOperationsCount;

    public LoopCommand() {
        this.random = new Random();
        this.openCommand = new OpenCommand();
        this.closeCommand = new CloseCommand();
        this.addCommand = new AddCommand();
        this.topicCommand = new TopicCommand();
    }

    @Override
    public String id() {
        return "loop";
    }

    @Override
    public void execute(ClientContext clientContext, String[] args) {
        int numberOfIterations = 0;
        effectiveFinalOperationsCount = 0;
        topicOperationsCount = 0;
        try {
            numberOfIterations = Integer.parseInt(args[1]);
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            System.err.println("Invalid number of iterations. Please provide a valid integer.");
            printUsage();
            return;
        }
        
        Map<Integer, Meeting> openMeetings = clientContext.getOpenMeetings();
        Map<Integer, Meeting> closedMeetings = clientContext.getClosedMeetings();

        for (int i = 0; i < numberOfIterations; i++) {
            int numOpen = openMeetings.size();
            int numClosed = closedMeetings.size();

            if (numOpen < OPEN_THRESHOLD) {
                openRandomMeeting(clientContext, openMeetings);
                continue;
            }

            int action = this.random.nextInt(ACTION_PROBABILITY_RANGE);
            if (action < (ACTION_PROBABILITY_RANGE * 0.25)) {
                handleOpenOrClose(clientContext, openMeetings, numOpen);
            } else if (action <= (ACTION_PROBABILITY_RANGE * 0.50)) {
                handleAddTopic(clientContext, openMeetings, closedMeetings, numOpen, numClosed);
            } else if (numOpen > 0) {
                handleAddParticipant(clientContext, openMeetings);
            }
        }
        System.out.println("\nLoop command completed " + numberOfIterations + " iterations with "
                + effectiveFinalOperationsCount + " effective operations (with " + topicOperationsCount + " topic operations).\n");
    }

    private void openRandomMeeting(ClientContext ctx, Map<Integer, Meeting> openMeetings) {
        int range = ctx.getMeetingRange();
        if (range <= 0)
            return;
        int meetingId = this.random.nextInt(range);
        openCommand.execute(ctx, new String[] { "open", Integer.toString(meetingId) });
        effectiveFinalOperationsCount++;
        openMeetings.put(meetingId, new Meeting(meetingId, ClientMeetingManager.MAX_PARTICIPANTS));
    }

    private void handleOpenOrClose(ClientContext ctx, Map<Integer, Meeting> openMeetings, int numOpen) {
        int action = this.random.nextInt(ACTION_PROBABILITY_RANGE);
        int meetingRange = ctx.getMeetingRange();

        boolean shouldOpen = (numOpen < OPEN_TARGET && action >= (ACTION_PROBABILITY_RANGE * 0.25))
                || (numOpen >= OPEN_TARGET && action < (ACTION_PROBABILITY_RANGE * 0.25));

        if (shouldOpen) {
            int meetingId = this.random.nextInt(meetingRange);
            openCommand.execute(ctx, new String[] { "open", Integer.toString(meetingId) });
            effectiveFinalOperationsCount++;
            openMeetings.put(meetingId, new Meeting(meetingId, ClientMeetingManager.MAX_PARTICIPANTS));
            return;
        }

        // Otherwise, close a meeting if possible
        if (numOpen > 0) {
            int meetingId = getRandomKey(openMeetings);
            if (meetingId != -1) {
                closeCommand.execute(ctx, new String[] { "close", Integer.toString(meetingId) });
                effectiveFinalOperationsCount++;
                openMeetings.remove(meetingId);
            }
        }
    }

    private void handleAddTopic(ClientContext ctx, Map<Integer, Meeting> openMeetings,
            Map<Integer, Meeting> closedMeetings, int numOpen, int numClosed) {
        Meeting meeting = null;
        int meetingId = -1;
        boolean participantFromOpenMeeting = this.random.nextBoolean();
        if (participantFromOpenMeeting && numOpen > 0) {
            meetingId = getRandomKey(openMeetings);
            meeting = openMeetings.get(meetingId);
        } else if (numClosed > 0) {
            meetingId = getRandomKey(closedMeetings);
            meeting = closedMeetings.get(meetingId);
        }
        if (meeting != null) {
            int numCandidates = meeting.numberOfParticipantsWithoutTopic();
            if (numCandidates > 0) {
                int participantId = getRandomParticipant(meeting, numCandidates);
                int topicRange = ctx.getTopicRange();
                int topic = this.random.nextInt(topicRange);
                meeting.setTopic(participantId, topic);
                topicCommand.execute(ctx,
                        new String[] { "topic", Integer.toString(meetingId), Integer.toString(participantId),
                                Integer.toString(topic) });
                effectiveFinalOperationsCount++;
                topicOperationsCount++;
            }
        }
    }

    private void handleAddParticipant(ClientContext ctx, Map<Integer, Meeting> openMeetings) {
        int meetingId = getRandomKey(openMeetings);
        Meeting meeting = openMeetings.get(meetingId);
        int participantRange = ctx.getParticipantRange();
        if (meetingId != -1 && participantRange > 0) {
            int participantId = this.random.nextInt(participantRange);
            meeting.add(participantId);
            addCommand.execute(ctx,
                    new String[] { "add", Integer.toString(meetingId), Integer.toString(participantId) });
            effectiveFinalOperationsCount++;
        }
    }

    // get a random key from a map
    private int getRandomKey(Map<Integer, ?> map) {
        int size = map.size();
        if (size == 0)
            return -1;
        int selection = this.random.nextInt(size);
        Iterator<Integer> ids = map.keySet().iterator();
        int key = -1;
        while (ids.hasNext() && (selection >= 0)) {
            key = ids.next();
            selection--;
        }
        return key;
    }

    // get a random participant without topic
    private int getRandomParticipant(Meeting meeting, int numCandidates) {
        Iterator<Integer> participants = meeting.participantsWithoutTopic();
        int selection = this.random.nextInt(numCandidates);
        int participantId = -1;
        while (participants.hasNext() && (selection >= 0)) {
            participantId = participants.next();
            selection--;
        }
        return participantId;
    }

    @Override
    public void printUsage() {
        System.out.println("Usage: loop <numberOfIterations>");
    }
}
