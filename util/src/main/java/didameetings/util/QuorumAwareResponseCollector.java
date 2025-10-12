package didameetings.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * enhanced response collector that supports multiple quorum configurations
 * and tracks which specific acceptors have responded.
 */
public class QuorumAwareResponseCollector<T> {
    private final GenericResponseProcessor<T> processor;
    private final ArrayList<T> collectedResponses = new ArrayList<>();
    private final Map<Integer, T> responsesByAcceptor = new HashMap<>();
    private final Set<Integer> respondingAcceptors = new HashSet<>();
    private final Map<Integer, QuorumConfiguration> quorumConfigs = new HashMap<>(); // ballot -> config
    private final Set<Integer> completedQuorums = new HashSet<>(); 
    
    private int received;
    private int pending;
    private boolean globalDone; // this is for when ALL responses are received
    
    public QuorumAwareResponseCollector(int maxResponses) {
        this.processor = null;
        this.received = 0;
        this.pending = maxResponses;
        this.globalDone = false;
    }
    
    public QuorumAwareResponseCollector(int maxResponses, GenericResponseProcessor<T> processor) {
        this.processor = processor;
        this.received = 0;
        this.pending = maxResponses;
        this.globalDone = false;
    }
    
    /**
     * add a quorum configuration that can be waited for
     */
    public void addQuorumConfiguration(int ballot, QuorumConfiguration config) {
        quorumConfigs.put(ballot, config);
    }
    
    /**
     * add a response from a specific acceptor
     */
    public synchronized void addResponse(int acceptorId, T response) {
        if (!this.globalDone) {
            collectedResponses.add(response);
            responsesByAcceptor.put(acceptorId, response);
            respondingAcceptors.add(acceptorId);
            
            if (this.processor != null) {
                this.globalDone = this.processor.onNext(this.collectedResponses, response);
            }
        }
        this.received++;
        this.pending--;
        if (this.pending == 0) {
            this.globalDone = true;
        }
        notifyAll(); // notify waiting threads that received count has changed
    }
    
    /**
     * record that an acceptor didn't respond
     */
    public synchronized void addNoResponse() {
        this.pending--;
        if (this.pending == 0) {
            this.globalDone = true;
        }
        notifyAll();
    }
    
    /**
     * wait for a majority of responses from a specific quorum configuration
     * this method can be called multiple times for different quorums in same collector without interfering with each other
     */
    public synchronized boolean waitForBallotQuorum(int ballot) {
        QuorumConfiguration config = quorumConfigs.get(ballot);
        if (config == null) {
            throw new IllegalArgumentException("Unknown quorum configuration: ballot=" + ballot);
        }
        
        // check if this quorum was already achieved
        if (completedQuorums.contains(ballot)) {
            System.out.println("[QuorumAwareResponseCollector] Quorum for ballot=" + ballot + " was already achieved");
            return true;
        }
        
        System.out.println("[QuorumAwareResponseCollector] Waiting for quorum: " + config);
        
        // wait until either the quorum is achieved OR all responses are received (globalDone)
        while (!this.globalDone && !config.hasMajority(respondingAcceptors)) {
            try {
                System.out.println("[QuorumAwareResponseCollector] Currently have " + 
                                 config.countResponses(respondingAcceptors) + "/" + config.getSize() + " responses for ballot=" + ballot +
                                 ". Waiting for more responses...");
                wait();
            } catch (InterruptedException _) {
                System.out.println("[QuorumAwareResponseCollector] waitUntilDone interrupted");
            }
        }
        
        boolean achieved = config.hasMajority(respondingAcceptors);
        if (achieved) {
            System.out.println("[QuorumAwareResponseCollector] Quorum for ballot=" + ballot + " achieved with " + 
                             config.countResponses(respondingAcceptors) + "/" + config.getSize() + " responses");
            completedQuorums.add(ballot); // mark this quorum as completed
        } else {
            System.out.println("[QuorumAwareResponseCollector] Could not achieve quorum for ballot=" + ballot + 
                             " (globalDone=" + globalDone + ", responses=" + config.countResponses(respondingAcceptors) + "/" + config.getSize() + ")");
        }
        
        return achieved;
    }

    public synchronized void waitForNumResponses(int numResponses) {
        while (!this.globalDone && this.collectedResponses.size() < numResponses) {
            try {
                wait();
            } catch (InterruptedException _) {
                System.out.println("[QuorumAwareResponseCollector waitForNumResponses()] waitForNumResponses interrupted");
            }
        }
    }
    
    public synchronized void waitUntilDone() {
        while (!this.globalDone) {
            try {
                wait();
            } catch (InterruptedException _) {
                System.out.println("[QuorumAwareResponseCollector waitUntilDone()] waitUntilDone interrupted");
            }
        }
    }
    
    // getters
    public ArrayList<T> getCollectedResponses() {
        return new ArrayList<>(collectedResponses);
    }
    
    public Map<Integer, T> getResponsesByAcceptor() {
        return new HashMap<>(responsesByAcceptor);
    }
    
    public Set<Integer> getRespondingAcceptors() {
        return new HashSet<>(respondingAcceptors);
    }
    
    public T getResponseFromAcceptor(int acceptorId) {
        return responsesByAcceptor.get(acceptorId);
    }
}