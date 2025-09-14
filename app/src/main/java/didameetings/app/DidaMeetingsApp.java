
package didameetings.app;

import java.util.*;

import didameetings.core.Meeting;
import didameetings.DidaMeetingsMainServiceGrpc;
import didameetings.configs.*;


public class DidaMeetingsApp {
	private boolean interactive_mode;
	private int maxSleepSeconds;
	private int numIterations;
	
	private String host;
	private int port;
	private DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[] async_stubs;
	private char schedule;
	private ConfigurationScheduler scheduler;

	private int meetingIdsRangeForRandomLoopCommands;
	private int topicIdsRangeForRandomLoopCommands;
	private int participantIdsRangeForRandomLoopCommands;

	private int serverCount;
	private int clientId;
	private int sequenceNumber;
	private int responsesNeeded;


	private Random random;

	private ClientMeetingManager clientMeetingManager;
	private GrpcClientManager grpcClientManager;

	public DidaMeetingsApp() {
		this.sequenceNumber = 0;
		this.responsesNeeded = 1;

		this.interactive_mode = true;
		this.maxSleepSeconds = 6;
		this.numIterations = 20;
		this.random = new Random();
		
		this.port = 8080;
		this.host = "localhost";
		this.schedule = 'A';
		this.scheduler = null;


		this.meetingIdsRangeForRandomLoopCommands = 1000;
		this.participantIdsRangeForRandomLoopCommands = 1000;
		this.topicIdsRangeForRandomLoopCommands = 1000;
	}

	private void doStuff() {
		final int OPEN_THRESHOLD = 5;
		final int OPEN_TARGET = 10;
		final int ACTION_PROBABILITY_RANGE = 4;

		int counter = 0;

		while (counter < numIterations) {
			Hashtable<Integer, Meeting> openMeetings = this.clientMeetingManager.getOpenMeetings();
			Hashtable<Integer, Meeting> closedMeetings = this.clientMeetingManager.getClosedMeetings();
			int numOpenMeetings = openMeetings.size();
			int numClosedMeetings = closedMeetings.size();

			if (numOpenMeetings < OPEN_THRESHOLD) {
				int meetingId = random.nextInt(meetingIdsRangeForRandomLoopCommands);
				// System.out.println("open " + meetingId + "\n");
				if (this.clientMeetingManager.open(meetingId)) {
					Meeting new_meeting = new Meeting(meetingId, ClientMeetingManager.MAX_PARTICIPANTS);
					openMeetings.put(meetingId, new_meeting);
				}
			} else {
				int action = random.nextInt(ACTION_PROBABILITY_RANGE);
				if (action < (ACTION_PROBABILITY_RANGE * 0.25)) {
					// open and close meetings
					action = random.nextInt(ACTION_PROBABILITY_RANGE);
					if (((numOpenMeetings < OPEN_TARGET) && (action >= (ACTION_PROBABILITY_RANGE * 0.25)))
							|| ((numOpenMeetings >= OPEN_TARGET) && (action < (ACTION_PROBABILITY_RANGE * 0.25)))) {
						int meetingId = random.nextInt(meetingIdsRangeForRandomLoopCommands);

						// System.out.println("open " + meetingId + "\n");
						this.clientMeetingManager.open(meetingId);
					} else if (numOpenMeetings > 0) {
						int selection = random.nextInt(numOpenMeetings);
						Enumeration<Integer> ids = openMeetings.keys();
						int meetingId = 0;

						while (ids.hasMoreElements() && (selection >= 0)) {
							meetingId = ids.nextElement();
							selection--;
						}

						// System.out.println("close " + meetingId + "\n");
						if (this.clientMeetingManager.close(meetingId)) {
							Meeting meeting = openMeetings.get(meetingId);
							openMeetings.remove(meetingId);
						}
					}
				} else if (action < (ACTION_PROBABILITY_RANGE * 0.50)) {
					// add topics to participants
					Meeting meeting = null;
					int meetingId = 0;

					int open_or_close = random.nextInt(2);
					if (open_or_close == 0) {
						int selection = random.nextInt(numOpenMeetings);
						Enumeration<Integer> ids = openMeetings.keys();

						while (ids.hasMoreElements() && (selection >= 0)) {
							meetingId = ids.nextElement();
							selection--;
						}
						meeting = openMeetings.get(meetingId);
					} else {
						int selection = random.nextInt(numClosedMeetings);
						Enumeration<Integer> ids = closedMeetings.keys();

						while (ids.hasMoreElements() && (selection >= 0)) {
							meetingId = ids.nextElement();
							selection--;
						}
						meeting = closedMeetings.get(meetingId);
					}
					if (meeting != null) {
						Enumeration<Integer> participants = meeting.participantsWithoutTopic();
						int n_candidates = meeting.numberOfParticipantsWithoutTopic();
						if (n_candidates > 0) {
							int selection = random.nextInt(n_candidates);
							int participantId = 0;
							while (participants.hasMoreElements() && (selection >= 0)) {
								participantId = participants.nextElement();
								selection--;
							}
							int topic = random.nextInt(this.topicIdsRangeForRandomLoopCommands);
							meeting.setTopic(participantId, topic);
							this.clientMeetingManager.topic(meetingId, participantId, topic);
						}
					}
				} else if (numOpenMeetings > 0) {
					// add participants to meetings
					int selection = random.nextInt(numOpenMeetings);
					Enumeration<Integer> ids = openMeetings.keys();
					int meetingId = 0;

					while (ids.hasMoreElements() && (selection >= 0)) {
						meetingId = ids.nextElement();
						selection--;
					}
					int participantId = random.nextInt(participantIdsRangeForRandomLoopCommands);

					// System.out.println("add participant " + participantId + " to meetings " + meetingId + "\n");
					this.clientMeetingManager.add(meetingId, participantId);
				}
			}
			counter++;
		}
	}

	public void parseArgs(String[] args) {
		int length = args.length;
		int cursor = 0;

		cursor = 1;
		while (cursor < length) {
			String option = args[cursor];
			String[] option_parts = option.split(" ");
			String option_name = option_parts[0].toLowerCase();
			String option_parameter = option_parts.length > 1 ? option_parts[1] : null;

			switch (option_name) {
				case "--help":
					System.out.printf("\n--help");
					System.out.printf("\n--mrange meetingrange");
					System.out.printf("\n--prange participantrange");
					System.out.printf("\n--trange topicrange");
					System.out.printf("\n--lenght looplenght");
					System.out.printf("\n--sleep sleeprange");
					System.out.printf("\n-i (iterative mode)\n");
					cursor++;
					break;
				case "--mrange":
					if (option_parameter == null)
						System.err.println("missing meetingrange");
					else
						meetingIdsRangeForRandomLoopCommands = Integer.parseInt(option_parameter);
					break;
				case "--trange":
					if (option_parameter == null)
						System.err.println("missing topicrange");
					else
						topicIdsRangeForRandomLoopCommands = Integer.parseInt(option_parameter);
					break;
				case "--prange":
					if (option_parameter == null)
						System.err.println("missing participantrange");
					else
						participantIdsRangeForRandomLoopCommands = Integer.parseInt(option_parameter);
					break;
				case "--lenght":
					if (option_parameter == null)
						System.err.println("missing looplenght");
					else
						numIterations = Integer.parseInt(option_parameter);
					break;
				case "--sleep":
					if (option_parameter == null)
						System.err.println("missing sleeprange");
					else
						maxSleepSeconds = Integer.parseInt(option_parameter);
					break;
				case "-i":
					interactive_mode = true;
					break;
				default:
					System.err.println("Unknown option");
					break;
			}
			cursor++;
		}
	}

	public void goInteractive() {
		Scanner scanner = new Scanner(System.in);
		String command;

		boolean keep_going = true;

		while (keep_going) {
			System.out.print("app> ");
			command = scanner.nextLine();
			String[] commandParts = command.split(" ");
			String mainCommand = commandParts[0].toLowerCase();
			String parameter1 = commandParts.length > 1 ? commandParts[1] : null;
			String parameter2 = commandParts.length > 2 ? commandParts[2] : null;
			String parameter3 = commandParts.length > 3 ? commandParts[3] : null;

			switch (mainCommand) {
				case "help":
					System.out.println("\thelp");
					System.out.println("\topen meeting_id");
					System.out.println("\tclose meeting_id");
					System.out.println("\tadd meeting_id participant_id");
					System.out.println("\ttopic meeting_id participant_id topic_id");
					System.out.println("\tshow");
					System.out.println("\tloop");
					System.out.println("\tmrange meeting-range");
					System.out.println("\tprange participant-range");
					System.out.println("\ttrange topic-range");
					System.out.println("\tlenght loop-lenght");
					System.out.println("\ttime sleep-range");
					System.out.println("\texit");
					break;
				case "open":
					System.out.println("open " + parameter1);
					if (parameter1 != null) {
						try {
							int meetingId = Integer.parseInt(parameter1);
							if (this.clientMeetingManager.open(meetingId))
								System.out.println("meeting with id " + meetingId + " is open.");
							else
								System.out.println("failed to open " + meetingId);
						} catch (NumberFormatException e) {
							System.out.println("usage: open meeting_id");
						}
					} else
						System.out.println("usage: open meeting_id");
					break;
				case "close":
					System.out.println("close " + parameter1);
					if (parameter1 != null) {
						try {
							int meetingId = Integer.parseInt(parameter1);
							if (this.clientMeetingManager.close(meetingId))
								System.out.println("meeting with id " + meetingId + " is closed.");
							else
								System.out.println("failed to close " + meetingId);
						} catch (NumberFormatException e) {
							System.out.println("usage: close meeting_id");
						}
					} else
						System.out.println("usage: close meeting_id");
					break;
				case "topic":
					System.out.println("topic " + parameter1 + " " + parameter2 + " " + parameter3);
					if (parameter1 != null && parameter2 != null && parameter3 != null) {
						try {
							int meetingId = Integer.parseInt(parameter1);
							int participantId = Integer.parseInt(parameter2);
							int topicId = Integer.parseInt(parameter3);
							if (this.clientMeetingManager.topic(meetingId, participantId, topicId))
								System.out.println(
										"added topic " + topicId + " to participant " + participantId + " in meeting  " + meetingId);
							else
								System.out.println(
										"failed to add topic " + topicId + " to participant " + participantId + " in meeting " + meetingId);
						} catch (NumberFormatException e) {
							System.out.println("usage: topic meeting_id participant_id topic_id");
						}
					} else
						System.out.println("usage: lock meeting_idusage: topic meeting_id participant_id topic_id");
					break;
				case "add":
					System.out.println("add " + parameter1 + " " + parameter2);
					if (parameter1 != null && parameter2 != null) {
						try {
							int meetingId = Integer.parseInt(parameter1);
							int participantId = Integer.parseInt(parameter2);
							if (this.clientMeetingManager.add(meetingId, participantId))
								System.out.println("participant " + participantId + " added to meeting with id " + meetingId + ".");
							else
								System.out.println(
										"failed to add  participant " + participantId + " to meeting with id " + meetingId + ".");
						} catch (NumberFormatException e) {
							System.out.println("usage: add meeting_id participant_id");
						}
					} else
						System.out.println("usage: add meeting_id participant_id");
					break;
				case "show":
					try {
						this.clientMeetingManager.show(this.async_stubs);
					} catch (Exception e) {
					}
					break;
				case "lenght":
					System.out.println("lenght " + parameter1);
					if (parameter1 != null) {
						try {
							numIterations = Integer.parseInt(parameter1);
						} catch (NumberFormatException e) {
							System.out.println("usage: lenght loop-lenght");
						}
					} else
						System.out.println("usage: lenght loop-lenght");
					break;
				case "mrange":
					System.out.println("mrange " + parameter1);
					if (parameter1 != null) {
						try {
							meetingIdsRangeForRandomLoopCommands = Integer.parseInt(parameter1);
						} catch (NumberFormatException e) {
							System.out.println("usage: mrange meetings-range");
						}
					} else
						System.out.println("usage: mrange meetings-range");
					break;
				case "prange":
					System.out.println("prange " + parameter1);
					if (parameter1 != null) {
						try {
							participantIdsRangeForRandomLoopCommands = Integer.parseInt(parameter1);
						} catch (NumberFormatException e) {
							System.out.println("usage: prange participants-range");
						}
					} else
						System.out.println("usage: prange participants-range");
					break;
				case "time":
					System.out.println("time " + parameter1);
					if (parameter1 != null) {
						try {
							maxSleepSeconds = Integer.parseInt(parameter1);
						} catch (NumberFormatException e) {
							System.out.println("usage: time sleep-range");
						}
					} else
						System.out.println("usage: time sleep-range");
					break;
				case "loop":
					try {
						doStuff();
					} catch (Exception e) {
					}
					break;
				case "exit":
					keep_going = false;
					break;
				case "":
					break;
				default:
					System.out.println("Unknown command: " + mainCommand);
					break;
			}
		}
	}


	public void main_loop(String[] args) throws Exception {
		System.out.println(DidaMeetingsApp.class.getSimpleName());

		// receive and print arguments
		System.out.printf("Received %d arguments%n", args.length);
		for (int i = 0; i < args.length; i++) {
			System.out.printf("arg[%d] = %s%n", i, args[i]);
		}

		// check arguments
		if (args.length < 4) {
			System.err.println("Argument(s) missing!");
			System.err.printf("Usage: java %s client id host port schedule%n", DidaMeetingsApp.class.getName());
			return;
		}

		// set client id
		this.clientId = Integer.parseInt(args[0]);
		if ((this.clientId < 1) || (this.clientId > 99)) {
			System.err.println("Error: client id needs to be in interval [0,99].");
			return;
		}

		// set servers
		this.host = args[1];
		this.port = Integer.parseInt(args[2]);

		// set scheduler
		this.schedule = args[3].charAt(0);
		this.scheduler = new ConfigurationScheduler(schedule);
		this.serverCount = scheduler.allparticipants().size();

		
		// check arguments
		this.parseArgs(args);
		
		// print parameters
		System.out.println("Client id = " + this.clientId + " serverhost = " + this.host + " port = " + this.port);
		System.out.println("Client meetingIdsRangeForRandomLoopCommands = " + this.meetingIdsRangeForRandomLoopCommands + " participants_range = "
		+ this.participantIdsRangeForRandomLoopCommands + " maxSleepSeconds = " + this.maxSleepSeconds + " numIterations = " + this.numIterations);
		System.out.println("Interactive mode = " + this.interactive_mode);
		
		this.grpcClientManager = new GrpcClientManager(this.host, this.port, this.serverCount);
		
		// init the communication stuff
		this.grpcClientManager.initComms();

		DidaMeetingsMainServiceGrpc.DidaMeetingsMainServiceStub[] asyncStubs = this.grpcClientManager.getAsyncStubs();
		
		this.clientMeetingManager = new ClientMeetingManager(
			asyncStubs, this.serverCount, this.clientId, this.sequenceNumber, this.responsesNeeded
		);

		// do work
		if (interactive_mode == false)
			doStuff();
		else
			goInteractive();

		// shutdown
		System.out.println("closing channels...");
		this.grpcClientManager.terminateComms();
		System.out.println("Exiting...");

	}

	public static void main(String[] args) throws Exception {
		System.out.println("Starting...");

		DidaMeetingsApp app = new DidaMeetingsApp();

		app.main_loop(args);
	}
}
