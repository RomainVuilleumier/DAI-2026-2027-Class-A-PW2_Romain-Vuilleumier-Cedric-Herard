package Dactilo.Server;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Server {
    private static final String NOT_A_COMMAND = "ERROR 1";
    private static final String WRONG_FORMAT = "ERROR 2";
    private static final String WRONG_MOMENT = "ERROR 3";
    private static final String COMMAND_FAILED = "ERROR 4";

    static void Start(final int port, final int nbLobbies, final int nbClientPerLobby, final String pathToTextFile) {
        try (ServerSocket serverSocket = new ServerSocket(port);
             ExecutorService executorClient = Executors.newFixedThreadPool(nbLobbies * nbClientPerLobby)) {
            System.out.println("[Server] starting");
            System.out.println("[Server] listening on port " + port);
            String goal;
            try(BufferedReader inFile = new BufferedReader (new FileReader(pathToTextFile, StandardCharsets.UTF_8))){
                for (int i = 0; i < nbLobbies; i++) {
                        goal = inFile.readLine();
                    new GameData(goal, nbClientPerLobby); //the creation places itself in the queue of games to be filled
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

    public static class ClientHandler implements Runnable {
        private final Socket socket;
        public SimplePair<Integer, GameData> currentGame;

        public ClientHandler(Socket socket) {
            this.socket = socket;
        }

        /**
         * command to be run by the client
         */
        @Override
        public void run() {
            try (socket; // This allows to use try-with-resources with the socket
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
                    String input = in.readLine(); //we designed the whole system so that the \n is the end of the message
                    System.out.println("[Server] received textual data from client: " + input);
                    if (socket.isClosed()) continue;
                    if (currentGame != null){
                        output = commandInterpreter(input, currentGame.getSecond().goal);
                    } else {
                        output = commandInterpreter(input, null);
                    }
                    if (output == null){
                        break;
                    }

                    System.out.println("[Server] sends it's reply to the client: " + output.getFirst());
                    if (socket.isClosed()) continue;
                    out.write(output.getFirst() + "\n");
                    out.flush();
                    if (output.getSecond()) { //joined a game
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
         * interpreter for the command given by the client
         *
         * @param data         the text input
         * @param expectedText the goal of the game, the expected result in case of a commit
         * @return a pair of string and boolean where the string is the output to be sent and the boolean is if the client should wait for the game to start
         * @throws Exception in case of a very unexpected text given
         */
        public SimplePair<String, Boolean> commandInterpreter(String data, String expectedText) throws Exception {
            if (data == null){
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
                        String inputText = data.substring(parsedInput[0].length() + 1); //we ignore the command and the space after it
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