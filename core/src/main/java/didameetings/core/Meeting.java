package didameetings.core;

import java.util.*;
import java.util.stream.Collectors;

public class Meeting {
	private int id;
	private int max;
	private int nParticipants;
	private boolean closed;
	private Hashtable<Integer, Participant> participants;

	public Meeting(int id, int max) {
		this.id = id;
		this.max = max;
		this.nParticipants = 0;
		this.closed = false;
		this.participants = new Hashtable<Integer, Participant>();
	}

	public int max() {
		return this.max;
	}

	public int getId() {
		return this.id;
	}

	public boolean isClosed() {
		return this.closed;
	}

	public boolean add(int participantId) {
		Participant p;

		if (this.closed || (this.nParticipants >= this.max))
			return false;

		if (participants.containsKey(participantId)) {
			return false;
		}

		p = new Participant(participantId);
		this.participants.put(participantId, p);
		this.nParticipants++;
		return true;
	}

	public boolean setTopic(int participantId, int topic) {
		Participant p = this.participants.get(participantId);

		if (p == null)
			return false;
		else {
			p.setTopic(topic);
			return true;
		}
	}

	public int getTopic(int participantId) {
		Participant p = this.participants.get(participantId);

		if (p == null || p.getTopic() == -1)
			return -1;
		else
			return p.getTopic();
	}

	public boolean close() {
		if (!this.closed) {
			this.closed = true;
			return true;
		} else
			return false;
	}

	public Participant getParticipant(int id) {
		return participants.get(id);
	}

	public Enumeration<Integer> participantsWithTopic() {
		Vector<Integer> withTopic = participants.entrySet().stream()
				.filter(e -> e.getValue().getTopic() != -1)
				.map(Map.Entry::getKey)
				.collect(Collectors.toCollection(Vector::new));
		return withTopic.elements();
	}

	public Enumeration<Integer> participantsWithoutTopic() {
		Vector<Integer> withoutTopic = participants.entrySet().stream()
				.filter(e -> e.getValue().getTopic() == -1)
				.map(Map.Entry::getKey)
				.collect(Collectors.toCollection(Vector::new));
		return withoutTopic.elements();
	}

	public int numberOfParticipantsWithoutTopic() {
		return (int) this.participants.values().stream().filter(p -> p.getTopic() == -1).count();
	}

	public int size() {
		return this.nParticipants;
	}
}
