package didameetings.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import didameetings.DidaMeetingsPaxos.MultiPaxosReply;
import didameetings.DidaMeetingsPaxos.Entry;

public class MultiPaxosResponseProcessor extends GenericResponseProcessor<MultiPaxosReply> {

    public class InstanceState {
        int valBallot;
        int value;
        boolean decided;

        InstanceState(int valBallot, int value, boolean decided) {
            this.valBallot = valBallot;
            this.value = value;
            this.decided = decided;
        }

        public int getValue() {
            return this.value;
        }

        public int getValBallot() {
            return this.valBallot;
        }

        public boolean isDecided() {
            return this.decided;
        }
    }

    private boolean accepted;
    private int maxBallot;
    private Map<Integer, InstanceState> instancesState;
    private int lastDecided;

    public MultiPaxosResponseProcessor(List<Integer> undecidedInstances) {
        this.accepted = true;
        this.maxBallot = -1;
        this.instancesState = new HashMap<>();
        for (int instanceNumber : undecidedInstances) {
            this.instancesState.put(instanceNumber, new InstanceState(-1, -1, false));
        }
        this.lastDecided = -1;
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

    public int getLastDecided() {
        return this.lastDecided;
    }

    @Override
    boolean onNext(ArrayList<MultiPaxosReply> allResponses, MultiPaxosReply lastResponse) {
        if (!lastResponse.getAccepted()) { // leadership lost to a higher ballot
            System.out.println("[PhaseOneBogusProcessor] Received NACK from serverId=" + lastResponse.getServerId()
                    + " with maxBallot=" + lastResponse.getMaxBallot());
            System.out.println("[PhaseOneBogusProcessor] Giving up the leadership for now");
            this.accepted = false;
            this.maxBallot = Math.max(this.maxBallot, lastResponse.getMaxBallot());
            return true;
        }

        // check each instance of the acceptor
        for (Entry instance : lastResponse.getEntriesList()) {
            int instanceNumber = instance.getInstance();
            boolean isDecided = instance.getIsDecided();
            int instanceWriteBallot = instance.getWriteBallot();
            int instanceValue = instance.getValue();

            // keep the highest (valBallot,value) pair for each instance
            if (instanceValue > 0) { // if last_response.getValue() > 0, then this means that this acceptor has already accepted a value for this instance
                System.out.println("\n[PhaseOneBogusProcessor] Received ACK ACCEPTED for Paxos instance " + instanceNumber + " from serverId=" + lastResponse.getServerId() + " with value=" + instanceValue + ", valBallot=" + instanceWriteBallot + ", maxBallot=" + lastResponse.getMaxBallot());
                if (isDecided) {
                    System.out.println("[PhaseOneBogusProcessor] Instance " + instanceNumber + " is decided");
                    this.lastDecided = Math.max(this.lastDecided, instanceNumber);
                } else {
                    System.out.println("[PhaseOneBogusProcessor] Instance " + instanceNumber + " is NOT decided");
                }

                InstanceState instanceState = instancesState.get(instanceNumber); // no need to check for null, we initialized all instances that we know we will receive
                if (instanceWriteBallot > instanceState.valBallot) {
                    instancesState.put(instanceNumber, new InstanceState(instanceWriteBallot, instanceValue, isDecided));
                }
            } else {
                System.out.println("\n[PhaseOneBogusProcessor] Received ACK PROMISE for Paxos instance " + instanceNumber + " from serverId=" + lastResponse.getServerId() + " with NO accepted value, maxBallot=" + lastResponse.getMaxBallot());
            }
        }

        return false;
    }

}
