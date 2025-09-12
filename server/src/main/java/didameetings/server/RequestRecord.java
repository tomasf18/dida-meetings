package didameetings.server;

public class RequestRecord {
    private int requestid;
    private DidaMeetingsCommand request;
    private boolean response_available;
    private boolean response_value;

    public RequestRecord(int id) {
        this.requestid = id;
        this.request = null;
        this.response_available = false;
        this.response_value = false;
    }

    public RequestRecord(int id, DidaMeetingsCommand requestCommand) {
        this.requestid = id;
        this.request = requestCommand;
        this.response_available = false;
        this.response_value = false;
    }

    // Getter and Setter methods for all fields
    public DidaMeetingsCommand getRequest() {
        return this.request;
    }

    public int getId() {
        return this.requestid;
    }

    public void setRequest(DidaMeetingsCommand requestCommand) {
        this.request = requestCommand;
    }

    public boolean getResponseValue() {
        return this.response_value;
    }

    /**
     * Sets the response value and marks the response as available.
     * <p>
     * This method is synchronized to ensure thread safety. It updates the {@code response_value}
     * and sets {@code response_available} to {@code true}, then notifies all waiting threads.
     *
     * @param resp the response value to set.
     */
    public synchronized void setResponse(boolean resp) {
        this.response_value = resp;
        this.response_available = true;
        this.notifyAll();
    }

    /**
     * Waits for a response to become available.
     * <p>
     * This method blocks the calling thread until {@code response_available} is set to {@code true}.
     * It uses the object's monitor to wait and is synchronized to ensure thread safety.
     * If the thread is interrupted while waiting, the interruption is ignored.
     *
     * @return the value of {@code response_value} once a response is available.
     */
    public synchronized boolean waitForResponse() {
        while (this.response_available == false) {
            try {
                wait();
            } catch (InterruptedException e) {
            }
        }
        return this.response_value;
    }
}
