package didameetings.core;

import java.util.*;

public class MeetingManager {
	private Hashtable<Integer, Meeting> open_meetings;
	private Hashtable<Integer, Meeting> closed_meetings;

	public MeetingManager() {
		this.open_meetings = new Hashtable<Integer, Meeting>();
		this.closed_meetings = new Hashtable<Integer, Meeting>();
	}

	public boolean open(Integer meeting_id, int max) {
		Meeting new_meeting = this.open_meetings.get(meeting_id);

		if (new_meeting != null)
			return false;

		new_meeting = this.closed_meetings.get(meeting_id);
		if (new_meeting != null)
			return false;

		new_meeting = new Meeting(meeting_id, max);
		this.open_meetings.put(meeting_id, new_meeting);
		return true;
	}

	public boolean add(Integer meeting_id, Integer participant_id) {
		Meeting meeting = this.open_meetings.get(meeting_id);

		if (meeting == null)
			return false;

		return meeting.add(participant_id);
	}

	public boolean setTopic(Integer meeting_id, Integer participant_id, int topic_id) {
		Meeting meeting = this.open_meetings.get(meeting_id);

		if (meeting == null)
			meeting = this.closed_meetings.get(meeting_id);

		if (meeting == null)
			return false;

		return meeting.setTopic(participant_id, topic_id);
	}

	/* Add a participant and close the meeting if it's full */
	public boolean addAndClose(Integer meeting_id, Integer participant_id) {
		Meeting meeting = this.open_meetings.get(meeting_id);

		if (meeting != null) {
			meeting.add(participant_id);
			if (meeting.size() == meeting.max()) {
				// Reuse the close logic from the close() method for consistency
				close(meeting_id);
			}
			return true;
		} else
			return false;
	}

	public boolean close(Integer meeting_id) {
		Meeting meeting = this.closed_meetings.get(meeting_id);

		if (meeting != null)
			return true;

		meeting = this.open_meetings.get(meeting_id);

		if (meeting == null)
			return false;

		meeting.close();

		this.closed_meetings.put(meeting_id, meeting);
		this.open_meetings.remove(meeting_id);
		return true;
	}

	public Enumeration<Integer> participantsWithTopic(int meeting_id) {
		Meeting meeting = this.open_meetings.get(meeting_id);
		if (meeting == null)
			meeting = this.closed_meetings.get(meeting_id);
		if (meeting == null)
			return null;
		else
			return meeting.participantsWithTopic();
	}

	public Enumeration<Integer> participantsWithoutTopic(int meeting_id) {
		Meeting meeting = this.open_meetings.get(meeting_id);
		if (meeting == null)
			meeting = this.closed_meetings.get(meeting_id);
		if (meeting == null)
			return null;
		else
			return meeting.participantsWithoutTopic();
	}

       public boolean dump() {
	       dumpMeetings("Open meetings", this.open_meetings);
	       dumpMeetings("Closed meetings", this.closed_meetings);
	       System.out.println("\n -----------    done     ----------- \n");
	       return true;
       }

       // Helper method to print meetings from a Hashtable
       private void dumpMeetings(String label, Hashtable<Integer, Meeting> meetings) {
	       System.out.println("\n ----------- " + label + " ----------- \n");
	       Enumeration<Integer> ids = meetings.keys();
	       while (ids.hasMoreElements()) {
		       Integer meetingId = ids.nextElement();
		       Meeting m = meetings.get(meetingId);
		       System.out.println("\n\t Meeting " + meetingId);

		       System.out.println("\n\t\t with topic: ");
		       Enumeration<Integer> participantsList = m.participantsWithTopic();
		       while (participantsList.hasMoreElements()) {
			       Integer participantId = participantsList.nextElement();
			       int topic = m.getTopic(participantId);
			       System.out.println("\n\t\t\t(" + participantId + "," + topic + ") ");
		       }

		       System.out.println("\n\t\t without topic: ");
		       participantsList = m.participantsWithoutTopic();
		       while (participantsList.hasMoreElements()) {
			       Integer participantId = participantsList.nextElement();
			       System.out.println("\n\t\t\t(" + participantId + ") ");
		       }
	       }
       }
}
