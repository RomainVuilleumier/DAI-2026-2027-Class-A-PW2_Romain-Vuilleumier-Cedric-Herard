# DAI-2026-2027-Class-A-PW2 — Multiplayer Speed Typing Competition

**Authors:** Cédric Hérard & Romain Vuilleumier

**Dactilo** is a command-line client/server multiplayer network application typing competition written in Java( *CLI* managed by **Picocli** with an interactive **Lanterna** terminal interface). Multiple players connect over TCP to a central server, are automatically matched into game lobbies, and race in real time to type a target prompt with maximum speed and accuracy.

---

## Features

### Client
- **Terminal User Interface (TUI):** Built with [Lanterna](https://github.com/mabe02/lanterna), featuring dedicated screens for the waiting **Lobby**, active **Race**, and **Results** summary.
- **Automatic Lobby Matchmaking:** Connects to the server using the TCP application protocol (`JOIN`) and automatically retries if lobbies are temporarily full (`ERROR 4`).
- **Real-Time Client-Side Validation & Metrics:** Validates keystrokes locally without network latency, displaying live color-coded feedback (correct/incorrect characters) alongside **Words Per Minute (WPM)**, **Accuracy (%)**, **Progress (%)**, and **Elapsed Time (s)**.
- **Replay & Quick Exit Controls:** Press `Enter` on the results screen to join a new round, or `Esc` at any time to cleanly exit.
- **Offline Practice Mode:** Launch with `--local` to run a standalone local race without needing a running server.

### Server
- **Concurrent Lobby Management:** Pre-allocates configurable game lobbies from a UTF-8 text file and assigns incoming players to open slots using thread-safe queues and locks.
- **Synchronized Race Start:** Uses a `CyclicBarrier` to ensure all players in a full lobby receive the `START <text>` prompt at the exact same moment.
- **Submission Verification & Ranking:** Validates submitted strings (`COMMIT <text>`), requests retries on mismatches (`REDO`), and assigns final race placements (`RESULT <position>`) in order of completion.

---

## Project Structure

```text
src/
├── main/
│   ├── java/Dactilo/
│   │   ├── Client/
│   │   │   ├── Client.java          # TCP client networking & protocol state machine
│   │   │   ├── ClientCmd.java       # Picocli CLI entry point for the client
│   │   │   ├── GameLogic.java       # Round lifecycle & UI/calculator coordinator
│   │   │   ├── KeyHandler.java      # Keyboard input handling & debounce filtering
│   │   │   ├── TypeCalculator.java  # Real-time WPM, accuracy & progress engine
│   │   │   └── ui/
│   │   │       └── TerminalUi.java  # Lanterna terminal rendering (Lobby, Race, Results)
│   │   └── Server/
│   │       ├── Server.java          # Multi-threaded TCP server & command interpreter
│   │       ├── ServerCmd.java       # Picocli CLI entry point for the server
│   │       ├── GameData.java        # Thread-safe lobby state, barrier & slot management
│   │       └── SimplePair.java      # Generic pair utility
│   └── resources/
│       └── dactilo.txt              # Target sentences loaded by the server
└── test/
    └── java/
        ├── PacketTest.java          # Protocol packet & error code unit tests
        └── TypingTest.java          # Typing metrics, key handler & UI state tests
```

---
### General Workflow
1. The client opens a TCP connection with the server and sends the `JOIN` command to enter a waiting room (*lobby*).
2. As soon as the required number of players is reached in a *lobby*, the server simultaneously triggers the start of the race (`START <text>`).
3. Each player copies the reference text in their terminal. The interface displays real-time speed in words per minute (**WPM**), accuracy rate (**%**), progress (**%**), and elapsed time (**s**).
4. Once the text is completed, the client submits its answer (`COMMIT <text>`) to the server, which checks for an exact match and returns the final ranking (`RESULT <position>`). On the results screen, the player can press `Enter` to join a new round or `Esc` to quit cleanly.

---

## Application Protocol Specification

Communication uses **TCP** on port **1234** with **UTF-8** newline-delimited (`\n`) messages. Keywords are uppercase and case-sensitive.

| Sender | Message | Arguments | Description |
| :--- | :--- | :--- | :--- |
| Client | `JOIN` | — | Requests placement into an available game lobby |
| Server | `OK` | — | Confirms the client has joined a lobby |
| Server | `START <text>` | `text` | Broadcasts the prompt to copy and starts the race |
| Client | `COMMIT <text>` | `text` | Submits the completed text to the server for validation |
| Server | `REDO` | — | Indicates a text mismatch; client must re-submit |
| Server | `RESULT <position>` | `position` | Confirms valid submission and returns final rank (`1` = 1st) |
| Server | `ERROR <code>` | `1`–`4` | `1`: Unknown command, `2`: Bad format, `3`: Wrong state, `4`: Lobbies full |

**[View the full protocol specification (`ApplicationProtocol.md`)](./ApplicationProtocol.md)**

---

## Building and Testing (Maven)

This project uses **Java 25** and **Maven**.

### Build the project and generate the JAR

```bash
./mvnw clean package
```

The executable JAR is generated at `target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar`.

### Run JUnit unit tests

```bash
./mvnw test
```

---

## Command-Line Usage (CLI)

### Start the `server`

By default, the server listens on TCP port **`1234`**, manages **`10`** *lobbies* of up to **`10`** players each, and loads target texts from `src/main/resources/dactilo.txt`.

```bash
java -jar target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar server \
  --tcp-port 1234 \
  --maxLobbies 10 \
  --playerperlobby 2 \
  --textfile src/main/resources/dactilo.txt
```

| Option | Default Value | Description |
| :--- | :--- | :--- |
| `--tcp-port` | `1234` | Server TCP listening port |
| `--maxLobbies` | `10` | Maximum number of game lobbies managed by the server |
| `--playerperlobby` | `10` | Number of players required to start a game in a *lobby* |
| `--textfile` | `src/main/resources/dactilo.txt` | Path to the file containing target texts to copy (one line per *lobby*) |

### Start the `client`

By default, the client connects to **`localhost`** on TCP port **`1234`**.

```bash
java -jar target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar client \
  --host localhost \
  --tcp-port 1234 \
  --user Player1
```

To test the terminal UI and the game locally without starting a server:

```bash
java -jar target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar client --local --user LocalPlayer
```

| Option | Default Value | Description |
| :--- | :--- | :--- |
| `--host` | `localhost` | Server IP address or hostname |
| `--tcp-port` | `1234` | Server TCP port |
| `--user` | `user-1234` | Username displayed in the player's UI |
| `--local` | `false` | Launches a local demo round without a network connection |

#### Terminal User Interface (TUI) Controls
* **During the race:**  `Typing` + `Backspace` to fix mistakes.
* **On the results screen:** `Enter` to join a new game without exiting the application.
* **At any time:** `Esc` (or `EOF`) to cleanly close the terminal and network connection.

---

## Running with Docker

A user only needs **Docker** to run the server and clients from the image published on GHCR (or built locally).

### pull the Docker image
```bash
docker pull ghcr.io/romainVuilleumier/dactilo:latest 
```

### Build the Docker image

```bash
docker build -t ghcr.io/romainVuilleumier/dactilo:latest .
```
#### Or if you already have the `DAI-2026-2027-Class-A-PW2_Romain-Vuilleumier-Cedric-Herard` repository locally and want to build it locally:
```bash
docker build -t dactilo:local .
```

### Start the Docker containers
#### (Replace `ghcr.io/romainVuilleumier/dactilo:latest` with `dactilo:local` if you built the image locally)
* ### Create a dedicated Docker network

```bash
docker network create dactilo-net
```
* ### Start the server

```bash
docker run -d \
  --name dactilo-server \
  --network dactilo-net \
  -p 1234:1234/tcp \
  ghcr.io/romainvuilleumier/dactilo:latest \
  server --tcp-port 1234 --maxLobbies 10 --playerperlobby 2 --textfile /app/dactilo.txt
```

* ### Start one or more interactive clients (in separate terminals)

The `-it` flag is required for the interactive Lanterna terminal user interface:

```bash
# Terminal 1 — Player 1
docker run -it --rm \
  --network dactilo-net \
  ghcr.io/romainvuilleumier/dactilo:latest \
  client --host dactilo-server --tcp-port 1234 --user Diva

# Terminal 2 — Player 2
docker run -it --rm \
  --network dactilo-net \
  ghcr.io/romainvuilleumier/dactilo:latest \
  client --host dactilo-server --tcp-port 1234 --user Hammond
```
* ### Clean up containers and network

```bash
docker stop dactilo-server && docker rm dactilo-server
docker network rm dactilo-net
```

---

## Publishing to GitHub Container Registry (GHCR)
An image stored only on your local machine is of no use to others. By publishing it to `ghcr.io`, you allow anyone to run your application simply using Docker.

1. Create a token. On GitHub, go to **Settings > Developer settings > Personal access tokens > Tokens (classic)**, then generate a token with the `write:packages` scope. Copy it; GitHub will only display it once.

2. Log in using your GitHub username and the token as your password:
```bash
docker login ghcr.io -u <username>
```
3. Tag and push the image. An image published to a registry includes its registry address in its name:
```bash
docker tag my-image ghcr.io/<username>/my-image:1.0
docker tag my-image ghcr.io/<username>/my-image:latest
docker push ghcr.io/<username>/my-image:1.0
docker push ghcr.io/<username>/my-image:latest
```
4. Make the package public. By default, new packages are private and only visible to you. Go to `https://github.com/<username>?tab=packages`, open the relevant package, and go to **Package settings > Danger Zone > Change visibility > Public**.

---
## Sources and ressources used
* https://docs.docker.com/c/dev/
* https://www.baeldung.com/java-record-keyword
* https://www.baeldung.com/java-synchronized
* https://www.baeldung.com/java-lanterna
* https://www.baeldung.com/java-picocli-create-command-line-program
* https://picocli.info/
* https://heigvd-dai-26.github.io/
* Ai has been used to help understand strange behavior while debugging the project and helped for the layout of the TUI