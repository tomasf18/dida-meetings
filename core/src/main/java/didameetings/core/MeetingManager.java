package didameetings.core;

import java.util.*;

public class MeetingManager {
	private Hashtable<Integer, Meeting> meetings;

	public MeetingManager() {
		this.meetings = new Hashtable<Integer, Meeting>();
	}

	public boolean open(int meetingId, int max) {
		Meeting newMeeting = this.meetings.get(meetingId);

		if (newMeeting != null)
			return false;

		newMeeting = new Meeting(meetingId, max);
		this.meetings.put(meetingId, newMeeting);
		return true;
	}

	public boolean add(int meetingId, int participantId) {
		Meeting meeting = this.meetings.get(meetingId);

		if (meeting == null || meeting.isClosed())
			return false;

		return meeting.add(participantId);
	}

	public boolean setTopic(int meetingId, int participantId, int topicId) {
		Meeting meeting = this.meetings.get(meetingId);

		if (meeting == null)
			return false;

		return meeting.setTopic(participantId, topicId);
	}

	/* Add a participant and close the meeting if it's full */
	public boolean addAndClose(int meetingId, int participantId) {
		Meeting meeting = this.meetings.get(meetingId);

		if (meeting != null && !meeting.isClosed()) {
			meeting.add(participantId);
			if (meeting.size() == meeting.max()) {
				// Reuse the close logic from the close() method for consistency
				close(meetingId);
			}
			return true;
		} else
			return false;
	}

	public boolean close(int meetingId) {
		Meeting meeting = this.meetings.get(meetingId);

		if (meeting == null)
			return false;

		if (meeting.isClosed())
			return true;

		else {
			meeting.close();
			return true;
		}
	}

	public Enumeration<Integer> participantsWithTopic(int meetingId) {
		Meeting meeting = this.meetings.get(meetingId);

		return meeting == null ? null : meeting.participantsWithTopic();
	}

	public Enumeration<Integer> participantsWithoutTopic(int meetingId) {
		Meeting meeting = this.meetings.get(meetingId);

		return meeting == null ? null : meeting.participantsWithoutTopic();
	}

	public boolean dump() {

		System.out.println("\n ----------- Open meetings ----------- \n");

		printMeetings(false);

		System.out.println("\n ----------- Closed meetings ----------- \n");

		printMeetings(true);

		System.out.println("\n -----------    done     ----------- \n");

		return true;
	}

	private void printMeetings(boolean closed) {
		List<Integer> filteredIds = this.meetings.keySet().stream()
				.filter(id -> {
					Meeting m = this.meetings.get(id);
					return m != null && m.isClosed() == closed;
				})
				.toList();

		for (int meetingId : filteredIds) {
			Meeting m = this.meetings.get(meetingId);

			System.out.println("\n\t Meeting " + meetingId);

			System.out.println("\n\t\t with topic: ");
			Enumeration<Integer> plist = m.participantsWithTopic();
			while (plist.hasMoreElements()) {
				int participantId = plist.nextElement();
				int topic = m.getTopic(participantId);
				System.out.println("\n\t\t\t(" + participantId + "," + topic + ") ");
			}

			System.out.println("\n\t\t without topic: ");
			plist = m.participantsWithoutTopic();
			while (plist.hasMoreElements()) {
				int participantId = plist.nextElement();
				System.out.println("\n\t\t\t(" + participantId + ") ");
			}
		}
	}
}
