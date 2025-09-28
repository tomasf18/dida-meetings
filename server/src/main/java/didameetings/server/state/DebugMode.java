package didameetings.server.state;

import java.util.Random;

enum Mode {
    FREEZE,
    SLOW,
    NONE
}

public class DebugMode {
    private Mode currentMode = Mode.NONE;
    private final Random random = new java.util.Random();

    public synchronized void freeze() {
        currentMode = Mode.FREEZE;
    }

    public synchronized void unfreeze() {
        currentMode = Mode.NONE;
        notifyAll();
    }

    public synchronized boolean isFrozen() {
        return currentMode == Mode.FREEZE;
    }

    public synchronized void awaitUnfrozen() {
        while (currentMode == Mode.FREEZE) {
            try {
                wait();
            } catch (InterruptedException ignored) {
            }
        }
    }

    public synchronized void enableSlowMode() {
        currentMode = Mode.SLOW;
    }

    public synchronized void disableSlowMode() {
        currentMode = Mode.NONE;
    }

    public boolean isInSlowMode() {
        return currentMode == Mode.SLOW;
    }

    public synchronized void slowModeSleep() {
        if (currentMode == Mode.SLOW) {
            try {
                Thread.sleep(randomSleepTime());
                notifyAll(); // in case someone is waiting for unfreeze
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public Mode getCurrentMode() {
        return currentMode;
    } 

    // sleep between 0.2 and 0.8 seconds
    private int randomSleepTime() {
        // return 2000 + random.nextInt(3001);
        return 200 + random.nextInt(601);
    }
}