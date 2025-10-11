package didameetings.server.state;

import java.util.LinkedHashMap;
import java.util.Map;

import didameetings.server.domain.RequestRecord;

public class RequestHistory {
  private Map<Integer, RequestRecord> requests;

  public RequestHistory() {
    this.requests = new LinkedHashMap<>();
    
    // no-op init
    RequestRecord noOpRequest = new RequestRecord(-1, null);
    noOpRequest.setRequest(null);
    noOpRequest.setResponse(true);
    noOpRequest.setPendingStatus(false);
    noOpRequest.setBeingProcessed(false);
    requests.put(-1, noOpRequest);
  }

  public synchronized RequestRecord getNoOpRequestRecord() {
    return this.requests.get(-1);
  }

  public synchronized RequestRecord getIfPending(int requestId) {
    RequestRecord reqRecord = this.requests.get(requestId);
    return (reqRecord != null && reqRecord.isPending()) ? reqRecord : null;
  }

  public synchronized RequestRecord getFirstPending() {
    return requests.values().stream()
        .filter(RequestRecord::isPending)
        .findFirst()
        .orElse(null);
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

  public synchronized RequestRecord getRequestRecordIfPendingAndAvailable(int requestId) {
    RequestRecord record = this.requests.get(requestId);
    return (record != null && record.isPending() && !record.isBeingProcessed()) ? record : null;
  }

  public synchronized RequestRecord getRequestRecord(int requestId) {
    return this.requests.get(requestId);
  }

  public synchronized RequestRecord moveToProcessed(int requestId) {
    RequestRecord record = this.requests.get(requestId);
    record.setPendingStatus(false);
    record.setBeingProcessed(false); // Reset the being processed flag
    return record;
  }

  public synchronized void removeRequest(int requestId) {
    this.requests.remove(requestId);
  }

  public Map<Integer, RequestRecord> getRequests() {
    return requests;
  }
}
