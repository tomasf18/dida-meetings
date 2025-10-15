package didameetings.util;

public class TopicResponseCollector {
    public enum Result { ACK_MAJORITY, NACK_MAJORITY, NO_MAJORITY }

    private final int majority;
    private int acks;
    private int nacks;
    private int pending;
    private boolean done = false; // this is for when ALL responses are received

    public TopicResponseCollector(int totalExpected, boolean localCanExecute) {
        this.pending = totalExpected;
        this.majority = (totalExpected / 2) + 1;
        if (localCanExecute) {
            this.acks = 1; this.nacks = 0;
        } else {
            this.acks = 0; this.nacks = 1;
        }
    }

    public synchronized void addResponse(boolean canExecute) {
        if (done) return;
        if (canExecute) acks++; else nacks++;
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
        if (acks >= majority || nacks >= majority || pending == 0) {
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

        if (acks >= majority) {
            System.out.println("[TopicResponseCollector waitForAckOrNackMajority()] Achieved ACK majority: " + this.acks + " ACKs");
            return Result.ACK_MAJORITY;
        } 

        if (nacks >= majority) { 
            System.out.println("[TopicResponseCollector waitForAckOrNackMajority()] Achieved NACK majority: " + this.nacks + " NACKs");
            return Result.NACK_MAJORITY;
        }

        System.out.println("[TopicResponseCollector waitForAckOrNackMajority()] All responses received without achieving majority: " + this.acks + " ACKs and " + this.nacks + " NACKs");
        return Result.NO_MAJORITY; // all replies received, no majority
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
        
        if (acks >= majority) {
            System.out.println("[TopicResponseCollector waitForAckOrNackMajority()] Achieved ACK majority: " + this.acks + " ACKs");
            return Result.ACK_MAJORITY;
        } 

        if (nacks >= majority) { 
            System.out.println("[TopicResponseCollector waitForAckOrNackMajority()] Achieved NACK majority: " + this.nacks + " NACKs");
            return Result.NACK_MAJORITY;
        }

        System.out.println("[TopicResponseCollector waitForAckOrNackMajority()] All responses received without achieving majority: " + this.acks + " ACKs and " + this.nacks + " NACKs");
        return Result.NO_MAJORITY; // all replies received, no majority
    }
}