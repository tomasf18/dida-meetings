package didameetings.app.domain;

import java.util.ArrayList;
import java.util.Hashtable;

import didameetings.DidaMeetingsMain.*;
import didameetings.core.Meeting;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import didameetings.DidaMeetingsMainServiceGrpc.*;
import java.util.Iterator;

public class ClientMeetingManager {
	public static final int MAX_PARTICIPANTS = 10;

	private final int serverCount;
	private final int clientId;
	private int sequenceNumber;
	private final int responsesNeeded;
	private final Hashtable<Integer, Meeting> openMeetings;
	private final Hashtable<Integer, Meeting> closedMeetings;
	private final DidaMeetingsMainServiceStub[] asyncStubs;

	public ClientMeetingManager(DidaMeetingsMainServiceStub[] asyncStubs, int serverCount,
			int clientId, int sequenceNumber, int responsesNeeded) {
		this.serverCount = serverCount;
		this.clientId = clientId;
		this.sequenceNumber = sequenceNumber;
		this.responsesNeeded = responsesNeeded;

		this.openMeetings = new Hashtable<Integer, Meeting>();
		this.closedMeetings = new Hashtable<Integer, Meeting>();
		this.asyncStubs = asyncStubs;
	}

	public boolean open(int meetingId) {
		// TODO
//		this.sequenceNumber = this.sequenceNumber + 1;
//		int reqId = this.sequenceNumber * 100 + clientId;
//		boolean result = false;
//
//		// System.out.println("Reqid " + reqId);
//		// System.out.println("Meeting id " + meetingId);
//
//		OpenRequest.Builder openRequest = OpenRequest.newBuilder();
//		openRequest.setReqId(reqId);
//		openRequest.setMeetingId(meetingId);
//
//		ArrayList<OpenReply> openResponses = new ArrayList<OpenReply>();
//		GenericResponseCollector<OpenReply> openCollector = new GenericResponseCollector<OpenReply>(
//				openResponses, serverCount);
//
//		for (int i = 0; i < serverCount; i++) {
//			CollectorStreamObserver<DidaMeetingsMain.OpenReply> openObserver = new CollectorStreamObserver<DidaMeetingsMain.OpenReply>(
//					openCollector);
//			this.asyncStubs[i].open(openRequest.build(), openObserver);
//		}
//		openCollector.waitForQuorum(responsesNeeded);
//		if (openResponses.size() >= responsesNeeded) {
//			Iterator<DidaMeetingsMain.OpenReply> openIterator = openResponses.iterator();
//			DidaMeetingsMain.OpenReply openReply = openIterator.next();
//			result = openReply.getResult();
//			if (result) {
//				System.out.println("Meeting opened with id " + meetingId + "\n");
//			} else {
//				System.out.println("Open meeting operation failed\n");
//			}
//		} else
//			System.out.println("Panic...error opening a meeting\n");
//
//		return result;
    return false;
  }

	public boolean add(int meetingId, int participantId) {
		// TODO
//		this.sequenceNumber = this.sequenceNumber + 1;
//		int reqId = this.sequenceNumber * 100 + clientId;
//		boolean result = false;
//
//		// System.out.println("Reqid " + reqId);
//		// System.out.println("Meeting id " + meetingId + " participant id " +
//		// participantId);
//
//		DidaMeetingsMain.AddRequest.Builder add_request = DidaMeetingsMain.AddRequest.newBuilder();
//		add_request.setReqId(reqId);
//		add_request.setMeetingId(meetingId);
//		add_request.setParticipantId(participantId);
//
//		ArrayList<DidaMeetingsMain.AddReply> add_responses = new ArrayList<DidaMeetingsMain.AddReply>();
//		GenericResponseCollector<DidaMeetingsMain.AddReply> add_collector = new GenericResponseCollector<DidaMeetingsMain.AddReply>(
//				add_responses, serverCount);
//
//		for (int i = 0; i < serverCount; i++) {
//			CollectorStreamObserver<DidaMeetingsMain.AddReply> add_observer = new CollectorStreamObserver<DidaMeetingsMain.AddReply>(
//					add_collector);
//			this.asyncStubs[i].add(add_request.build(), add_observer);
//		}
//		add_collector.waitForQuorum(responsesNeeded);
//		if (add_responses.size() >= responsesNeeded) {
//			Iterator<DidaMeetingsMain.AddReply> add_iterator = add_responses.iterator();
//			DidaMeetingsMain.AddReply add_reply = add_iterator.next();
//			result = add_reply.getResult();
//			if (result) {
//				System.out.println(
//						"Added participant with id " + participantId + " to meeting with id " + meetingId + "\n");
//			} else {
//				System.out.println("Add participant to meeting operation failed\n");
//			}
//		} else
//			System.out.println("Panic...error adding a participant to a meeting\n");
//
//		return result;
    return false;
  }

	public boolean topic(int meetingId, int participantId, int topic) {
		// TODO
//		this.sequenceNumber = this.sequenceNumber + 1;
//		int reqId = this.sequenceNumber * 100 + clientId;
//		boolean result = false;
//
//		// System.out.println("Reqid " + reqId);
//		// System.out.println("Meeting id " + meetingId);
//
//		DidaMeetingsMain.TopicRequest.Builder topic_request = DidaMeetingsMain.TopicRequest.newBuilder();
//		topic_request.setReqId(reqId);
//		topic_request.setMeetingId(meetingId);
//		topic_request.setParticipantId(participantId);
//		topic_request.setTopicId(topic);
//
//		ArrayList<DidaMeetingsMain.TopicReply> topic_responses = new ArrayList<DidaMeetingsMain.TopicReply>();
//		GenericResponseCollector<DidaMeetingsMain.TopicReply> topic_collector = new GenericResponseCollector<DidaMeetingsMain.TopicReply>(
//				topic_responses, serverCount);
//
//		for (int i = 0; i < serverCount; i++) {
//			CollectorStreamObserver<DidaMeetingsMain.TopicReply> topic_observer = new CollectorStreamObserver<DidaMeetingsMain.TopicReply>(
//					topic_collector);
//			this.asyncStubs[i].topic(topic_request.build(), topic_observer);
//		}
//		topic_collector.waitForQuorum(responsesNeeded);
//		if (topic_responses.size() >= responsesNeeded) {
//			Iterator<DidaMeetingsMain.TopicReply> topic_iterator = topic_responses.iterator();
//			DidaMeetingsMain.TopicReply topic_reply = topic_iterator.next();
//			result = topic_reply.getResult();
//			if (result) {
//				System.out.println(
//						"Meeting with id " + meetingId + " participant with id " + participantId + " and topic " + topic
//								+ "\n");
//			} else {
//				System.out.println("Topic operation failed\n");
//			}
//		} else
//			System.out.println("Panic...error while adding topic to a participant in a meeting\n");
//
//		return result;
    return false;
  }

	public boolean close(int meetingId) {
		// TODO
//		this.sequenceNumber = this.sequenceNumber + 1;
//		int reqId = this.sequenceNumber * 100 + clientId;
//		boolean result = false;
//
//		// System.out.println("Reqid " + reqId);
//		// System.out.println("Meeting id " + meetingId);
//
//		DidaMeetingsMain.CloseRequest.Builder close_request = DidaMeetingsMain.CloseRequest.newBuilder();
//		close_request.setReqId(reqId);
//		close_request.setMeetingId(meetingId);
//
//		ArrayList<DidaMeetingsMain.CloseReply> close_responses = new ArrayList<DidaMeetingsMain.CloseReply>();
//		GenericResponseCollector<DidaMeetingsMain.CloseReply> close_collector = new GenericResponseCollector<DidaMeetingsMain.CloseReply>(
//				close_responses, serverCount);
//
//		for (int i = 0; i < serverCount; i++) {
//			CollectorStreamObserver<DidaMeetingsMain.CloseReply> close_observer = new CollectorStreamObserver<DidaMeetingsMain.CloseReply>(
//					close_collector);
//			this.asyncStubs[i].close(close_request.build(), close_observer);
//		}
//		close_collector.waitForQuorum(responsesNeeded);
//		if (close_responses.size() >= responsesNeeded) {
//			Iterator<DidaMeetingsMain.CloseReply> close_iterator = close_responses.iterator();
//			DidaMeetingsMain.CloseReply close_reply = close_iterator.next();
//			result = close_reply.getResult();
//			if (result) {
//				System.out.println("Meeting closed with id " + meetingId + "\n");
//			} else {
//				System.out.println("Close meeting operation failed\n");
//			}
//		} else
//			System.out.println("Panic...error closing a meeting\n");
//
//		return result;
    return false;
  }

	public boolean show() {
		// TODO
//		this.sequenceNumber = this.sequenceNumber + 1;
//		int reqId = this.sequenceNumber * 100 + clientId;
//		boolean result = false;
//
//		// System.out.println("Reqid " + reqId);
//
//		DidaMeetingsMain.DumpRequest.Builder dump_request = DidaMeetingsMain.DumpRequest.newBuilder();
//		dump_request.setReqId(reqId);
//
//		ArrayList<DidaMeetingsMain.DumpReply> dump_responses = new ArrayList<DidaMeetingsMain.DumpReply>();
//		GenericResponseCollector<DidaMeetingsMain.DumpReply> dump_collector = new GenericResponseCollector<DidaMeetingsMain.DumpReply>(
//				dump_responses, serverCount);
//
//		for (int i = 0; i < serverCount; i++) {
//			CollectorStreamObserver<DidaMeetingsMain.DumpReply> dump_observer = new CollectorStreamObserver<DidaMeetingsMain.DumpReply>(
//					dump_collector);
//			this.asyncStubs[i].dump(dump_request.build(), dump_observer);
//		}
//		dump_collector.waitForQuorum(responsesNeeded);
//		if (dump_responses.size() >= responsesNeeded) {
//			Iterator<DidaMeetingsMain.DumpReply> dump_iterator = dump_responses.iterator();
//			DidaMeetingsMain.DumpReply dump_reply = dump_iterator.next();
//			result = dump_reply.getResult();
//			if (result) {
//				System.out.println("Dump requested\n");
//			} else {
//				System.out.println("Dump failed\n");
//			}
//		} else
//			System.out.println("Panic...error on dump request\n");
//
//		return result;
    return false;
  }

	// Getters and Setters

	public Hashtable<Integer, Meeting> getOpenMeetings() {
		return openMeetings;
	}

	public Hashtable<Integer, Meeting> getClosedMeetings() {
		return closedMeetings;
	}
}
