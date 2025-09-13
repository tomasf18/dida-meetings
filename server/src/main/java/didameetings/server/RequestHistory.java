
package didameetings.server;

import java.util.Map;
import java.util.LinkedHashMap;

public class RequestHistory {
    private Map<Integer, RequestRecord> requests;

    public RequestHistory() {
        this.requests = new LinkedHashMap<>();
    }

    public synchronized RequestRecord getIfPending(int requestId) {
        RequestRecord record = this.requests.get(requestId);
        return (record != null && record.isPending()) ? record : null;
    }

    public synchronized RequestRecord getFirstPending() {
        return requests.values().stream()
                .filter(r -> r.isPending())
                .findFirst()
                .orElse(null);
    }

    public synchronized RequestRecord getIfProcessed(int requestId) {
        RequestRecord record = this.requests.get(requestId);
        return (record != null && !record.isPending()) ? record : null;
    }

    public synchronized RequestRecord getIfExists(int requestId) {
        return requests.get(requestId);
    }

    public synchronized void addToPending(int requestId, RequestRecord record) {
        this.requests.put(requestId, record);
    }

    public synchronized RequestRecord moveToProcessed(int requestId) {
        RequestRecord record = this.requests.get(requestId);
        record.setPendingStatus(false);
        return record;
    }
}
