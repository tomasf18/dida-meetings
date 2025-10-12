package didameetings.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.stream.Collectors;

import didameetings.DidaMeetingsPaxos.MultiPaxosReply;
import didameetings.DidaMeetingsPaxos.Entry;

public class MultiPaxosResponseProcessor extends GenericResponseProcessor<MultiPaxosReply> {

    public class InstanceState {
        int valBallot;
        int value;

        InstanceState() {
            this.valBallot = -1;
            this.value = -1;
        }

        public void setValBallot(int valBallot) {
            this.valBallot = valBallot;
        }

        public void setValue(int value) {
            this.value = value;
        }

        public int getValue() {
            return this.value;
        }

        public int getValBallot() {
            return this.valBallot;
        }
    }

    private int maxBallot;
    private boolean accepted;
    private Map<Integer, InstanceState> instancesState;
    private int lastPaxosInstanceNumberFromAcceptors;

    public MultiPaxosResponseProcessor() {
        this.maxBallot = -1;
        this.accepted = true;
        this.instancesState = new HashMap<>();
        this.lastPaxosInstanceNumberFromAcceptors = -1;
    }

    public boolean getAccepted() {
        return this.accepted;
    }

    public int getMaxBallot() {
        return this.maxBallot;
    }

    public Map<Integer, InstanceState> getInstances() {
        return this.instancesState;
    }

    public LinkedHashSet<Integer> getBallotsFromReceivedInstances() {
        return instancesState.values().stream()
            .map(InstanceState::getValBallot)
            .sorted((a, b) -> Integer.compare(b, a))
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public int getLastPaxosInstanceNumberFromAcceptors() {
        return this.lastPaxosInstanceNumberFromAcceptors;
    }

    @Override
    boolean onNext(ArrayList<MultiPaxosReply> allResponses, MultiPaxosReply lastResponse) {
        if (!lastResponse.getAccepted()) { // leadership lost to a higher ballot
            System.out.println("[PhaseOneProcessor onNext()] Received NACK from serverId=" + lastResponse.getServerId() + " with maxBallot=" + lastResponse.getMaxBallot());
            System.out.println("[PhaseOneProcessor onNext()] Giving up the leadership for now");
            this.accepted = false;
            this.maxBallot = Math.max(this.maxBallot, lastResponse.getMaxBallot());
            return true;
        }

        // check each instance of the acceptor
        for (Entry instance : lastResponse.getEntriesList()) {
            int instanceNumber = instance.getInstance();
            int instanceWriteBallot = instance.getWriteBallot();
            int instanceValue = instance.getValue();
            boolean instanceDecided = instance.getDecided();
            
            lastPaxosInstanceNumberFromAcceptors = Math.max(lastPaxosInstanceNumberFromAcceptors, instanceNumber);

            if (instanceDecided) {
                System.out.println("\n[PhaseOneProcessor onNext()] Received ACK DECIDED for Paxos instance " + instanceNumber + " from serverId=" + lastResponse.getServerId() + " with value=" + instanceValue + ", valBallot=" + instanceWriteBallot + ", maxBallot=" + lastResponse.getMaxBallot());
                System.out.println("[PhaseOneProcessor onNext()] This instance is already decided, skipping it"); // eventually it will be learned
                continue;
            }
            
            if (!this.instancesState.containsKey(instanceNumber)) {
                this.instancesState.put(instanceNumber, new InstanceState());
            }
            
            // keep the highest (valBallot,value) pair for each instance
            if (instanceValue > 0) { // if last_response.getValue() > 0, then this means that this acceptor has already accepted a value for this instance
                System.out.println("\n[PhaseOneProcessor onNext()] Received ACK ACCEPTED for Paxos instance " + instanceNumber + " from serverId=" + lastResponse.getServerId() + " with value=" + instanceValue + ", valBallot=" + instanceWriteBallot + ", maxBallot=" + lastResponse.getMaxBallot());
                
                InstanceState instanceState = instancesState.get(instanceNumber); // no need to check for null, we initialized all instances that we know we will receive
                if (instanceWriteBallot > instanceState.getValBallot()) {
                    instanceState.setValBallot(instanceWriteBallot);
                    instanceState.setValue(instanceValue);
                }
            } else {
                System.out.println("\n[PhaseOneProcessor onNext()] Received ACK PROMISE for Paxos instance " + instanceNumber + " from serverId=" + lastResponse.getServerId() + " with NO accepted value, maxBallot=" + lastResponse.getMaxBallot());
            }
        }

        return false;
    }

}
