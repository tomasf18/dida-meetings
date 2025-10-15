package didameetings.server.state;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import didameetings.server.domain.DidaMeetingsCommand;
import didameetings.server.domain.RequestRecord;

public class RequestHistory {
  private final Map<Integer, RequestRecord> requests;

  public RequestHistory() {
    this.requests = new ConcurrentHashMap<>();
    
    // no-op init
    RequestRecord noOpRequest = new RequestRecord(-1, null);
    noOpRequest.setRequest(null);
    noOpRequest.setResponse(true);
    noOpRequest.setPendingStatus(false);
    noOpRequest.setBeingProcessed(false);
    requests.put(-1, noOpRequest);
  }

  public RequestRecord getNoOpRequestRecord() {
    return this.requests.get(-1);
  }

  public synchronized RequestRecord getFirstAvailablePending() {
    return requests.values().stream()
        .filter(reqRecord -> reqRecord.isPending() && !reqRecord.isBeingProcessed())
        .findFirst()
        .orElse(null);
  }

  public synchronized void addToPending(int requestId, RequestRecord record) {
    this.requests.put(requestId, record);
    this.notifyAll();
  }

  public synchronized boolean checkIfRequestAlreadyInHistory(DidaMeetingsCommand command) {
    return requests.values().stream()
        .anyMatch(reqRecord -> reqRecord.getRequest() != null && reqRecord.getRequest().equals(command));
  }

  public synchronized boolean checkIfRequestAlreadyInHistoryAndProcessed(DidaMeetingsCommand command) {
    return requests.values().stream()
        .anyMatch(reqRecord -> reqRecord.getRequest() != null && reqRecord.getRequest().equals(command) && reqRecord.isExecuted());
  }

  public synchronized RequestRecord getRequestRecord(int requestId) {
    return this.requests.get(requestId);
  }

  public void moveToProcessed(int requestId) {
    RequestRecord record = this.requests.get(requestId);
    record.setPendingStatus(false);
    record.setBeingProcessed(false); // Reset the being processed flag
  }
}
