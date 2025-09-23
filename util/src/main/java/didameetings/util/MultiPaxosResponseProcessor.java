package didameetings.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import didameetings.DidaMeetingsPaxos.AcceptedValue;
import didameetings.DidaMeetingsPaxos.MultiPaxosReply;

public class MultiPaxosResponseProcessor extends GenericResponseProcessor<MultiPaxosReply> {

    class InstanceState {
        int valBallot;
        int value;

        InstanceState(int valBallot, int value) {
            this.valBallot = valBallot;
            this.value = value;
        }
    }

    private boolean accepted;
    private int maxBallot;
    private Map<Integer, InstanceState> instancesState;

    public MultiPaxosResponseProcessor() {
        this.accepted = true;
        this.maxBallot = -1;
        this.instancesState = new HashMap<>();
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

    @Override
    boolean onNext(ArrayList<MultiPaxosReply> allResponses, MultiPaxosReply lastResponse) {
        if (!lastResponse.getAccepted()) { // leadership lost to a higher ballot
            this.accepted = false;
            this.maxBallot = Math.max(this.maxBallot, lastResponse.getMaxBallot());
            return true;
        }

        // check each instance of the acceptor
        for (AcceptedValue instance : lastResponse.getValuesList()) {
            int instanceNumber = instance.getInstance();
            int instanceBallot = instance.getBallot();
            int instanceValue = instance.getValue();

            // keep the highest (valBallot,value) pair for each instance
            if (instanceValue > 0) {
                InstanceState instState = instancesState.get(instanceNumber);
                if (instState == null || instanceBallot > instState.valBallot) {
                    instancesState.put(instanceNumber, new InstanceState(instanceBallot, instanceValue));
                }
            }
        }

        return false;
    }

}
