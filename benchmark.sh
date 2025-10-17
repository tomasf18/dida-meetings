#!/bin/bash
set -e

# ==============================
# CONFIGURATION
# ==============================
PORT=8080
CONFIG="C"
NUM_SERVERS=10

# Read args: N clients, M iterations
if [ $# -lt 2 ]; then
  echo "Usage: $0 <num_clients> <num_iterations>"
  echo "Example: $0 3 30"
  exit 1
fi

NUM_CLIENTS=$1
NUM_ITERATIONS=$2

# ==============================
# INITIALIZE LOG DIRECTORIES
# ==============================
mkdir -p ./client_logs
mkdir -p ./replica_logs

# ==============================
# CLEANUP
# ==============================
echo "[INFO] Cleaning up old logs..."
rm -f replica_logs/*.log client_logs/*.log console.log

# ==============================
# START REPLICAS
# ==============================
echo "[INFO] Starting $NUM_SERVERS replicas..."
cd server
for i in $(seq 0 $((NUM_SERVERS-1))); do
  echo "  -> Replica $i"
  mvn exec:java -Dexec.args="$PORT $i $CONFIG $NUM_SERVERS" > "../replica_logs/r$i.log" 2>&1 &
done

sleep 5  # give them time to initialize

# ==============================
# START CLIENTS
# ==============================
cd ../app
echo "[INFO] Starting $NUM_CLIENTS clients with $NUM_ITERATIONS iterations each..."
START_TIME=$(date +%s)

CLIENT_PIDS=()

for i in $(seq 1 $NUM_CLIENTS); do
  echo "  -> Client $i"
  mvn exec:java -Dexec.args="$i localhost $PORT $CONFIG --loop=$NUM_ITERATIONS" > "../client_logs/c$i.log" 2>&1 &
  CLIENT_PIDS+=($!)
done

# ==============================
# WAIT FOR CLIENTS TO FINISH
# ==============================
echo "[INFO] Waiting for clients to finish..."
for pid in "${CLIENT_PIDS[@]}"; do
  wait "$pid"
done

# ==============================
# KILL SERVERS
# ==============================

END_TIME=$(date +%s)
ELAPSED=$((END_TIME - START_TIME))

# ==============================
# COLLECT EXECUTION TIMES
# ==============================
cd ..
OUTPUT_FILE="benchmarks/runs_nofast_${NUM_CLIENTS}_${NUM_ITERATIONS}.txt"

echo "[INFO] Collecting execution times into $OUTPUT_FILE..."

for log in client_logs/c*.log; do
  if [ -f "$log" ]; then
    grep -h "EXECUTION TIME (ms):" "$log" | \
      sed -E 's/.*EXECUTION TIME \(ms\): *([0-9]+)/\1/' >> "$OUTPUT_FILE"
  fi
done

echo "---" >> "$OUTPUT_FILE"
echo "[INFO] Execution times appended to $OUTPUT_FILE"


# ==============================
# SUMMARY
# ==============================
echo
echo "===================================="
echo "[RESULTS]"
echo "Clients:         $NUM_CLIENTS"
echo "Iterations each: $NUM_ITERATIONS"
echo "Total time:      ${ELAPSED}s"
echo "===================================="

echo "[INFO] All clients completed. You can inspect replica logs with: tail -f <LOG_NAME>.log"
