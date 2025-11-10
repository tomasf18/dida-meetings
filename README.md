# Design and Implementation of Distributed Applications: Replicated Meeting Manager Application Using Paxos

### `Grade: 20/20`

-----

## Project Abstract

This repository contains the full implementation for the **`dida-meetings`** project, a fault-tolerant, replicated meeting management system. The application allows clients to create meetings, add participants, close meetings, and assign topics.

This project builds a robust, high-performance consensus system. The core implementation is extended to include:

  * **Paxos Consensus Algorithm** as the foundation. 
  * **Multi-Paxos** for efficient, low-latency consensus over multiple instances.
  * **Vertical Paxos** to support dynamic reconfiguration of the server roles and acceptor sets.
  * **Fast-Path "Blue" Operations** for topic-related commands, allowing them to bypass consensus for significant performance gains while maintaining eventual consistency.

The system is implemented in **Java** and uses **gRPC** for all inter-component communication.

[Click here](docs/project2526.pdf) to read the full project guidelines and requirements.  
[Click here](docs/report.pdf) to read the complete project report.

## Key Features

  * **Paxos Core:** Implemented a robust Paxos protocol ensuring safety and liveness in the presence of failures.
  * **Efficient Multi-Paxos:** Deploys a stable leader to propose values for consecutive instances without repeating the costly Phase 1, and pipelines Phase 2 proposals for concurrent progress.
  * **Dynamic Reconfiguration:** Implements Vertical Paxos, allowing the system to change learner and acceptor sets, and leader roles across different ballots without compromising safety.
  * **Optimized Fast-Path:** A "blue path" for `topic` operations that executes locally and bypasses consensus under safe conditions.
  * **Robust Fault Tolerance:** Includes `crash`, `freeze`, `slow`, and other debug modes to validate the system's safety and liveness under various failure conditions.
  * **Blue Ops Performance Gains:** The Fast Topic mechanism demonstrated significant latency reductions, performing **2.1x to 3.9x faster** than standard Paxos operations in high and low workload scenarios.

## System Architecture

The system consists of three main components that communicate via gRPC:

1.  **Clients:** Broadcast requests to servers.
2.  **Servers:** Act as replicated state machines (SMR). They maintain the application state (meetings, participants) and coordinate consensus using Paxos logic.
3.  **Console:** Issues administrative commands for debugging (e.g., `crash`, `freeze`) and dynamic reconfiguration (e.g., `newBallot`).

![Architecture](docs/architecture.png)

-----

## Application Functionality

The `dida-meetings` application supports four primary commands:

  * **OPEN:** Creates a new meeting with a unique identifier.
  * **ADD:** Adds a participant to an existing, open meeting.
  * **CLOSE:** Closes a meeting to new participants. This can be done by a client or automatically when `MAXCAPACITY` is reached.
  * **TOPIC:** Associates a topic with a participant in a meeting. This is an eventually consistent operation.

A more detailed description of the commands and their semantics can be found in the [project guidelines](docs/project2526.pdf).

-----

## Getting Started

### Requirements

The project requires the following packages:

  * **Java 22**
  * **Maven 3.8.4**
  * **Protoc 3.12**

### Environment

The project includes a template `setup_env.sh` which you may use as basis to download all necessary packages for the project execution. The current script was designed for Linux/Ubuntu distributions on an Intel x86 environments.  
You may extend this script for your target distribution/CPU architecture.

If so, it will keep all required packages in `INSTALL_DIR`, which can be activated by running
`source INSTALL_DIR/env.sh`.

### Compiling

#### **WARNING - Compilation Environment**

The project requires different `pom.xml` for the *contract* module depending on the CPU architecture/OS distribution.
The project currently has two pre-pepared poms:

- One for **ARM/M4 Mac-OS** based systems, named `arm-pom.xml`;
- One for **Intel/Linux** based systems, named `intel-pom.xml`;

Before the first compilation, copy your required contract pom and rename it to `pom.xml`.

To compile the project, run the following command in the root directory:

```bash
mvn clean install
```

### Deployment

The project is composed of three runnable components. For simplicity, all components might be run on `localhost`.

#### 1\. Servers

Servers run the core Paxos logic and maintain the replicated state.

Run the following command in the `server` directory:
`mvn exec:java -Dexec.args="{port} {id} {scheduler} {max}"`

  * **`{port}`**: Base port for all servers (e.g., `8080`). To simplify, all servers use the same base port. The server's actual port will be `{port} + {id}`.
  * **`{id}`**: Sequential ID of the server (e.g., `0`, `1`, `2`...).
  * **`{scheduler}`**: The configuration schedule to use (e.g., `A`, `B`, or `C`).
  * **`{max}`**: The maximum number of participants in a meeting.

#### 2\. Clients (App)

The clients execute transactions (e.g., `OPEN`, `ADD`).

Run the following command in the `app` directory:
`mvn exec:java -Dexec.args="{id} {host} {port} {scheduler}"`

  * **`{id}`**: Sequential ID of the client (starting from `1`).
  * **`{host}`**: Host for the servers (use `localhost`).
  * **`{port}`**: Base port of the servers (must match the servers' port).
  * **`{scheduler}`**: The scheduler used (must match the servers' schedule).

#### 3\. Console

The console issues administrative commands (e.g., `ballot`, `debug`).

Run the following command in the `consoleclient` directory:
`mvn exec:java -Dexec.args="{host} {port} {scheduler}"`

  * **`{host}`**: The host for all servers (use `localhost`).
  * **`{port}`**: Base port of the servers.
  * **`{scheduler}`**: The scheduler used.
