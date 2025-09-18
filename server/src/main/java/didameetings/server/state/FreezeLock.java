package didameetings.server.state;

public class FreezeLock {
    private boolean frozen = false;

    public synchronized void freeze() {
        frozen = true;
    }

    public synchronized void unfreeze() {
        frozen = false;
        notifyAll();
    }

    public synchronized boolean isFrozen() {
        return frozen;
    }

    public synchronized void awaitUnfrozen() {
        while (frozen) {
            try {
                wait();
            } catch (InterruptedException ignored) {}
        }
    }
}