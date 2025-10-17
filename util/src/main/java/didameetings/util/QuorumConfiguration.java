package didameetings.util;

import java.util.Set;
import java.util.HashSet;

/**
 * represents a quorum configuration for vertical Paxos
 * tracks which acceptors belong to this quorum and what constitutes a majority
 */
public class QuorumConfiguration {
    private final Set<Integer> acceptorIds;
    private final int majoritySize;
    private final int ballot;

    public QuorumConfiguration(int ballot, Set<Integer> acceptorIds) {
        this.ballot = ballot;
        this.acceptorIds = new HashSet<>(acceptorIds);
        this.majoritySize = (acceptorIds.size() / 2) + 1;
    }
    
    public Set<Integer> getAcceptorIds() {
        return new HashSet<>(acceptorIds);
    }
    
    public int getMajoritySize() {
        return majoritySize;
    }
    
    public int getSize() {
        return acceptorIds.size();
    }
    
    public int getConfigurationBallot() {
        return ballot;
    }
    
    public boolean containsAcceptor(int acceptorId) {
        return acceptorIds.contains(acceptorId);
    }
    
    /**
     * check if the given set of responding acceptors forms a majority of this quorum
     */
    public boolean hasMajority(Set<Integer> respondingAcceptors) {
        return countResponses(respondingAcceptors) >= majoritySize;
    }
    
    /**
     * count how many acceptors from this quorum are in the responding set
     */
    public int countResponses(Set<Integer> respondingAcceptors) {
        Set<Integer> intersection = new HashSet<>(acceptorIds);
        intersection.retainAll(respondingAcceptors);
        return intersection.size();
    }
    
    @Override
    public String toString() {
        return String.format("QuorumConfig[ballot=%d: %d acceptors, majority=%d, ids=%s]", 
                           ballot, acceptorIds.size(), majoritySize, acceptorIds);
    }
}