package didameetings.util;

public class TopicResponseCollector {
    public enum Result { ALLOWED_TO_EXECUTE_TOPIC, NOT_ALLOWED_TO_EXECUTE_TOPIC }

    private final int acksNeeded = 1; // I only need to know that at least one replica can execute (client broadcastes to all replicas)
    private int acks;
    private int pending;
    private boolean done = false; // this is for when ALL responses are received

    public TopicResponseCollector(int totalExpected) {
        this.acks = 0;
        this.pending = totalExpected;
    }

    public synchronized void addResponse(boolean canExecute) {
        if (done) return;
        if (canExecute) acks++;
        pending--;
        checkFinishConditions();
        notifyAll();
    }

    public synchronized void addNoResponse() {
        if (done) return;
        pending--;
        checkFinishConditions();
        notifyAll();
    }

    private void checkFinishConditions() {
        if (acks >= acksNeeded || pending == 0) {
            done = true;
        }
    }

    public synchronized Result waitForResult() {
        while (!done) {
            try {
                wait();
            } catch (InterruptedException _) {
                System.out.println("[QuorumAwareResponseCollector waitForResult()] waitForResult interrupted");
            }
        }

        if (acks >= acksNeeded) {
            System.out.println("[TopicResponseCollector waitForResult()] Received at least one ACK");
            return Result.ALLOWED_TO_EXECUTE_TOPIC;
        } 

        System.out.println("[TopicResponseCollector waitForResult()] Majority of server responses received without any ACK");
        return Result.NOT_ALLOWED_TO_EXECUTE_TOPIC; 
    }

    public synchronized Result waitForResultWithTimeout(long timeoutMs) {
        long end = (timeoutMs > 0) ? System.currentTimeMillis() + timeoutMs : 0L;
        while (!done) {
            long remaining = (timeoutMs > 0) ? end - System.currentTimeMillis() : Long.MAX_VALUE;
            if (timeoutMs > 0 && remaining <= 0) break;
            try {
                wait(timeoutMs > 0 ? remaining : 0);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        
        if (acks >= acksNeeded) {
            System.out.println("[TopicResponseCollector waitForResultWithTimeout()] Received at least one ACK");
            return Result.ALLOWED_TO_EXECUTE_TOPIC;
        }

        System.out.println("[TopicResponseCollector waitForResultWithTimeout()] Majority of server responses received without any ACK");
        return Result.NOT_ALLOWED_TO_EXECUTE_TOPIC; // all replies received, no majority
    }
}