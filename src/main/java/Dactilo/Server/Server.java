package Dactilo.Server;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * TCP server for Dactilo that initializes game lobbies from a text file,
 * accepts concurrent client connections, and interprets protocol commands.
 */
public class Server {

    private static final String NOT_A_COMMAND = "ERROR 1";
    private static final String WRONG_FORMAT = "ERROR 2";
    private static final String WRONG_MOMENT = "ERROR 3";
    private static final String COMMAND_FAILED = "ERROR 4";

    /**
     * Starts the TCP server socket, pre-populates game lobbies from the target text file,
     * and dispatches incoming client connections to a fixed thread pool.
     *
     * @param port             TCP port on which the server listens
     * @param nbLobbies        number of {@link GameData} lobbies to initialize
     * @param nbClientPerLobby maximum number of players per lobby
     * @param pathToTextFile   path to the UTF-8 text file supplying one target sentence per lobby
     */
    static void Start(final int port, final int nbLobbies, final int nbClientPerLobby, final String pathToTextFile) {
        try (ServerSocket serverSocket = new ServerSocket(port);
             ExecutorService executorClient = Executors.newFixedThreadPool(nbLobbies * nbClientPerLobby)) {
            System.out.println("[Server] starting");
            System.out.println("[Server] listening on port " + port);
            String goal;
            try (BufferedReader inFile = new BufferedReader(new FileReader(pathToTextFile, StandardCharsets.UTF_8))) {
                for (int i = 0; i < nbLobbies; i++) {
                    goal = inFile.readLine();
                    new GameData(goal, nbClientPerLobby);
                }
            } catch (IOException e) {
                throw new RuntimeException("[Server] File too short or not found, exception : ", e);
            }
            while (!serverSocket.isClosed()) {
                Socket clientSocket = serverSocket.accept();
                executorClient.submit(new ClientHandler(clientSocket));
            }
        } catch (IOException e) {
            System.out.println("[Server] exception: " + e);
        }
    }

    /**
     * Handles communication and protocol state for a single connected TCP client.
     */
    public static class ClientHandler implements Runnable {

        private final Socket socket;

        /** Pair holding the client's slot ID and joined {@link GameData}, or {@code null} if not in a lobby. */
        public SimplePair<Integer, GameData> currentGame;

        /**
         * Creates a handler bound to a connected client socket.
         *
         * @param socket connected client {@link Socket}
         */
        public ClientHandler(Socket socket) {
            this.socket = socket;
        }

        /**
         * Reads UTF-8 lines from the client socket, interprets protocol commands,
         * waits for lobby start when appropriate, and cleans up lobby membership on exit.
         */
        @Override
        public void run() {
            try (socket;
                 BufferedReader in =
                         new BufferedReader(
                                 new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter out =
                         new BufferedWriter(
                                 new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
                System.out.println(
                        "[Server] new client connected from "
                                + socket.getInetAddress().getHostAddress()
                                + ":"
                                + socket.getPort());

                SimplePair<String, Boolean> output;
                while (!socket.isClosed()) {
                    String input = in.readLine();
                    System.out.println("[Server] received textual data from client: " + input);
                    if (socket.isClosed()) continue;
                    if (currentGame != null) {
                        output = commandInterpreter(input, currentGame.getSecond().goal);
                    } else {
                        output = commandInterpreter(input, null);
                    }
                    if (output == null) {
                        break;
                    }

                    System.out.println("[Server] sends it's reply to the client: " + output.getFirst());
                    if (socket.isClosed()) continue;
                    out.write(output.getFirst() + "\n");
                    out.flush();
                    if (output.getSecond()) {
                        System.out.println("[Server] waits for the game to start");
                        try {
                            currentGame.getSecond().waitStart();
                            System.out.println("[Server] game started");
                            if (socket.isClosed()) continue;
                            out.write("START " + currentGame.getSecond().goal + "\n");
                            out.flush();
                        } catch (InterruptedException e) {
                            System.out.println("[Server] Stopped waiting without the game starting");
                            Thread.currentThread().interrupt();
                        }
                    }
                }
            } catch (Exception e) {
                System.out.println("[Server] exception: " + e);
            } finally {
                if (currentGame != null) {
                    System.out.println("[Server] The player " + currentGame.getFirst() + " of a game left");
                    currentGame.getSecond().leaveGame(currentGame.getFirst());
                    currentGame = null;
                }
            }
        }

        /**
         * Interprets a single protocol line sent by the client and produces the response
         * along with a flag indicating whether the client should wait for the lobby to start.
         *
         * @param data         raw line read from the client, or {@code null} on EOF/disconnect
         * @param expectedText expected target text of the active game, or {@code null} if none
         * @return a {@link SimplePair} of (response message, waitForStart flag), or {@code null}
         *         when the client disconnects
         * @throws Exception if a null command token is encountered
         */
        public SimplePair<String, Boolean> commandInterpreter(String data, String expectedText) throws Exception {
            if (data == null) {
                System.out.println("[Server] A player rage quitted");
                if (currentGame != null) {
                    System.out.println("[Server] The player " + currentGame.getFirst() + " of a game left");
                    currentGame.getSecond().leaveGame(currentGame.getFirst());
                    currentGame = null;
                }
                return null;
            }
            String[] parsedInput = data.split(" ");
            switch (parsedInput[0]) {
                case null:
                    throw new Exception("No commands to be interpreted");
                case "JOIN":
                    if (parsedInput.length != 1) {
                        return new SimplePair<>(WRONG_FORMAT, false);
                    } else if (currentGame != null) {
                        return new SimplePair<>(WRONG_MOMENT, false);
                    }
                    currentGame = GameData.findAndJoinGame();
                    if (currentGame == null) {
                        return new SimplePair<>(COMMAND_FAILED, false);
                    }
                    return new SimplePair<>("OK", true);
                case "COMMIT":
                    if (parsedInput.length == 1) {
                        return new SimplePair<>(WRONG_FORMAT, false);
                    } else if (currentGame == null || !currentGame.getSecond().Started()) {
                        return new SimplePair<>(WRONG_MOMENT, false);
                    } else {
                        String inputText = data.substring(parsedInput[0].length() + 1);
                        if (inputText.compareTo(expectedText) == 0) {
                            SimplePair<String, Boolean> temp = new SimplePair<>("RESULT " + currentGame.getSecond().getPosition(), false);
                            currentGame.getSecond().leaveGame(currentGame.getFirst());
                            currentGame = null;
                            return temp;
                        } else {
                            return new SimplePair<>("REDO", false);
                        }
                    }
                default:
                    return new SimplePair<>(NOT_A_COMMAND, false);
            }
        }
    }
}