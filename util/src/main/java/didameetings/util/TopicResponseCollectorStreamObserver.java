package didameetings.util;

import didameetings.DidaMeetingsTopic.CanExecuteTopicCommandReply;
import io.grpc.stub.StreamObserver;

public class TopicResponseCollectorStreamObserver implements StreamObserver<CanExecuteTopicCommandReply> {
    private final TopicResponseCollector collector;
    private boolean done = false;

    public TopicResponseCollectorStreamObserver(TopicResponseCollector collector) {
        this.collector = collector;
    }

    @Override
    public void onNext(CanExecuteTopicCommandReply response) {
        System.out.println("\n[TopicResponseCollectorStreamObserver] Received canExecuteTopic response: ack=" + response.getCanExecute());
        if (!done) {
            done = true;
            collector.addResponse(response.getCanExecute());
        }
    }

    @Override
    public void onError(Throwable t) {
        System.err.println("[TopicResponseCollectorStreamObserver] Error from canExecuteTopic: " + t.getMessage());
        if (!done) {
            done = true;
            collector.addNoResponse();
        }
    }

    @Override
    public void onCompleted() {
        if (!done) {
            done = true;
            collector.addNoResponse();
        }
    }
}
