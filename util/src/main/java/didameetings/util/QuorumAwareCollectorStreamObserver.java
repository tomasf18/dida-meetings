package didameetings.util;

import io.grpc.stub.StreamObserver;

/**
 * stream observer that knows which acceptor it's receiving from
 */
public class QuorumAwareCollectorStreamObserver<T> implements StreamObserver<T> {

    private final QuorumAwareResponseCollector<T> collector;
    private final int replicaId;
    private boolean done;

    public QuorumAwareCollectorStreamObserver(QuorumAwareResponseCollector<T> collector, int replicaId) {
        this.collector = collector;
        this.replicaId = replicaId;
        this.done = false;
    }

    @Override
    public void onNext(T value) {
        System.out.println("\n[QuorumAwareCollectorStreamObserver] Received response from replica " + replicaId + ": \n" + value.toString());
        if (!this.done) {
            collector.addResponse(replicaId, value);
            this.done = true;
        }
    }

    @Override
    public void onError(Throwable t) {
        System.err.println("[QuorumAwareCollectorStreamObserver] Error from replica " + replicaId + ": " + t.getMessage());
        if (!this.done) {
            collector.addNoResponse();
            this.done = true;
        }
    }

    @Override
    public void onCompleted() {
        if (!this.done) {
            collector.addNoResponse();
            this.done = true;
        }
    }
}