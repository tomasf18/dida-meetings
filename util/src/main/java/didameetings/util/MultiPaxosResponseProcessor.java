package didameetings.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import didameetings.DidaMeetingsPaxos.MultiPaxosReply;
import didameetings.DidaMeetingsPaxos.EntryReply;
import didameetings.configs.Schedule;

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

    private Schedule schedule;
    private int lowBallot;
    private int highBallot;
    private int maxBallot;
    private boolean accepted;
    private Map<Integer, InstanceState> instancesState;
    private int lastPaxosInstanceNumberFromAcceptors;

    public MultiPaxosResponseProcessor(Schedule schedule, int lowBallot, int highBallot) {
        this.schedule = schedule;
        this.lowBallot = lowBallot;
        this.highBallot = highBallot;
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

    public int getLastPaxosInstanceNumberFromAcceptors() {
        return this.lastPaxosInstanceNumberFromAcceptors;
    }

    @Override
    boolean onNext(ArrayList<MultiPaxosReply> allResponses, MultiPaxosReply lastResponse) {
        if (!lastResponse.getAccepted()) { // leadership lost to a higher ballot
            System.out.println("[MultiPaxosResponseProcessor onNext()] Received NACK from serverId=" + lastResponse.getServerId() + " with maxBallot=" + lastResponse.getMaxBallot());
            System.out.println("[MultiPaxosResponseProcessor onNext()] Giving up the leadership for now");
            this.accepted = false;
            this.maxBallot = Math.max(this.maxBallot, lastResponse.getMaxBallot());
            return true;
        }

        // check each instance of the acceptor
        for (EntryReply instance : lastResponse.getEntriesList()) {
            if(instance.getDecided()) {
                System.out.println("[MultiPaxosResponseProcessor onNext()] Skipping decided instance " + instance.getInstance());
                continue;
            }
            int instanceNumber = instance.getInstance();
            int instanceWriteBallot = instance.getWriteBallot();
            int instanceValue = instance.getValue();
            
            lastPaxosInstanceNumberFromAcceptors = Math.max(lastPaxosInstanceNumberFromAcceptors, instanceNumber);
            if (!this.instancesState.containsKey(instanceNumber)) {
                this.instancesState.put(instanceNumber, new InstanceState());
            }

            // keep the highest (valBallot,value) pair for each instance
            if (instanceValue > 0) { // if last_response.getValue() > 0, then this means that this acceptor has already accepted a value for this instance
                System.out.println("\n[MultiPaxosResponseProcessor onNext()] Received ACK ACCEPTED for Paxos instance " + instanceNumber + " from serverId=" + lastResponse.getServerId() + " with value=" + instanceValue + ", valBallot=" + instanceWriteBallot + ", maxBallot=" + lastResponse.getMaxBallot());
                
                InstanceState instanceState = instancesState.get(instanceNumber); // no need to check for null, we initialized all instances that we know we will receive
                if (instanceWriteBallot > instanceState.getValBallot()) {
                    instanceState.setValBallot(instanceWriteBallot);
                    instanceState.setValue(instanceValue);
                }
            } else {
                System.out.println("\n[MultiPaxosResponseProcessor onNext()] Received ACK PROMISE for Paxos instance " + instanceNumber + " from serverId=" + lastResponse.getServerId() + " with NO accepted value, maxBallot=" + lastResponse.getMaxBallot());
            }
        }

        return false;
    }

}
