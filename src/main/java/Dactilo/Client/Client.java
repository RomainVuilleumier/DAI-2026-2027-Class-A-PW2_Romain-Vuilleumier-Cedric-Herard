package Dactilo.Client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;

import Dactilo.Server.*;

/**
 * TCP network client for Dactilo that manages the connection lifecycle,
 * protocol exchange ({@code JOIN}, {@code START}, {@code COMMIT}, {@code REDO}, {@code RESULT}),
 * and coordination with the local {@link GameLogic} and terminal UI.
 */
public class Client {

    /** Active TCP socket connected to the game server. */
    static Socket socket;

    /**
     * Connects to the typing server over TCP and runs the client game loop
     * until the connection is closed or an unrecoverable error occurs.
     *
     * @param port     TCP port of the game server
     * @param hostName hostname or IP address of the game server
     * @param pseudo   player username displayed in the client UI and logs
     */
    static void Start(int port, String hostName, String pseudo) {
        System.out.println("[Client " + pseudo + "] starting with pseudo " + pseudo);
        System.out.println("[Client " + pseudo + "] connecting to " + hostName + ":" + port);
        String answer;

        try {
            socket = new Socket(hostName, port);
            try (BufferedReader in =
                         new BufferedReader(
                                 new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter out =
                         new BufferedWriter(
                                 new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
                System.out.println("[Client " + pseudo + "] connected to " + hostName + ":" + port);

                while (!socket.isClosed()) {
                    Semaphore endgame = new Semaphore(0);
                    GameLogic gameLogic = new GameLogic(hostName + ":" + port, pseudo, endgame, new quitConnection(socket, endgame));
                    if (socket.isClosed()) {
                        break;
                    }
                    gameLogic.showLobby();
                    Thread gamethread = createGamethread(gameLogic);
                    gamethread.start();

                    Join(out);
                    answer = in.readLine();
                    AnswerToJoin(answer, out, in);
                    answer = in.readLine();

                    if (answer == null || !answer.startsWith("START ")) {
                        throw new Exception("Expected START message");
                    }

                    System.out.println("[Client " + pseudo + "] Game started: " + answer);
                    String[] parsedInput = answer.split(" ");
                    String inputText = answer.substring(parsedInput[0].length() + 1);
                    gameLogic.startGame(inputText);

                    System.out.println("[Client " + pseudo + "] The ui started");
                    endgame.acquire();
                    if (socket.isClosed()) {
                        System.out.println("[Client " + pseudo + "]leaving the game");
                        break;
                    }
                    System.out.println("[Client " + pseudo + "]game finished");
                    Commit(out, getCommitAnswer(gameLogic));
                    answer = in.readLine();
                    int pos = AnswerToCommit(answer, out, in, gameLogic);
                    System.out.println("[Client " + pseudo + "] The position achieved by " + pseudo + " in the game is " + pos);
                    gameLogic.finishGame(pos);
                    gamethread.join();
                }

                System.out.println("[Client " + pseudo + "] closing connection");
            }
        } catch (Exception e) {
            System.out.println("[Client " + pseudo + "] exception: " + e);
        } finally {
            if (socket != null && !socket.isClosed()) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * Creates a daemon thread running the Lanterna terminal UI for the current game session.
     *
     * @param gameLogic client game controller owning the UI instance
     * @return configured daemon {@link Thread} for UI rendering and input polling
     */
    private static Thread createGamethread(GameLogic gameLogic) {
        Thread gamethread = new Thread(() -> {
            try {
                gameLogic.getUi().start();
            } catch (IOException e) {
                throw new RuntimeException("Erreur lors du lancement de la partie locale", e);
            }
        });
        gamethread.setDaemon(true);
        return gamethread;
    }

    /**
     * Handles the server response to a {@code JOIN} command, retrying when {@code ERROR 4}
     * indicates no lobby is currently available.
     *
     * @param input line received from the server
     * @param out   UTF-8 writer connected to the server socket
     * @param in    UTF-8 reader connected to the server socket
     * @throws Exception if the response is null, malformed, or an unexpected error occurs
     */
    public static void AnswerToJoin(String input, BufferedWriter out, BufferedReader in) throws Exception {
        String[] parsedInput = input.split(" ");
        switch (parsedInput[0]) {
            case null:
                throw new Exception("No commands to be interpreted");
            case "OK":
                return;
            case "ERROR":
                if (parsedInput.length == 1) {
                    throw new Exception("no ERROR code received");
                } else {
                    switch (parsedInput[1]) {
                        case null:
                            throw new Exception("no ERROR code received");
                        case "4":
                            System.out.println("[Client] Failed to find a server, trying again");
                            Join(out);
                            input = in.readLine();
                            AnswerToJoin(input, out, in);
                            return;
                        default:
                            throw new Exception("unExpected answer");
                    }
                }
            default:
                throw new Exception("Unknown command");
        }
    }

    /**
     * Handles the server response to a {@code COMMIT} command, resending the typed text
     * on {@code REDO} or {@code ERROR 2}, and returning the player's rank on {@code RESULT}.
     *
     * @param input line received from the server
     * @param out   UTF-8 writer connected to the server socket
     * @param in    UTF-8 reader connected to the server socket
     * @param game  active {@link GameLogic} instance holding the player's typed text
     * @return final placement position reported by the server
     * @throws Exception if the response is null, malformed, or indicates an invalid protocol state
     */
    public static int AnswerToCommit(String input, BufferedWriter out, BufferedReader in, GameLogic game) throws Exception {
        String[] parsedInput = input.split(" ");
        switch (parsedInput[0]) {
            case null:
                throw new Exception("No commands to be interpreted");
            case "REDO":
                Commit(out, getCommitAnswer(game));
                input = in.readLine();
                return AnswerToCommit(input, out, in, game);
            case "RESULT":
                if (parsedInput.length == 1) {
                    throw new Exception("no position received");
                }
                return Integer.parseInt(parsedInput[1]);
            case "ERROR":
                if (parsedInput.length == 1) {
                    throw new Exception("no ERROR code received");
                } else {
                    switch (parsedInput[1]) {
                        case "2":
                            Commit(out, getCommitAnswer(game));
                            input = in.readLine();
                            return AnswerToCommit(input, out, in, game);
                        case "3":
                            throw new Exception("Tried to commit while not even in a game or having waited for it to start");
                    }
                }
            default:
                throw new Exception("Unknown command");
        }
    }

    /**
     * Sends a {@code COMMIT <text>} line to the server and flushes the stream.
     *
     * @param out          UTF-8 writer connected to the server socket
     * @param textToCommit typed text submitted for validation
     * @throws IOException if writing to the output stream fails
     */
    private static void Commit(BufferedWriter out, String textToCommit) throws IOException {
        out.write("COMMIT " + textToCommit + "\n");
        out.flush();
    }

    /**
     * Sends a {@code JOIN} line to the server and flushes the stream.
     *
     * @param out UTF-8 writer connected to the server socket
     * @throws IOException if writing to the output stream fails
     */
    private static void Join(BufferedWriter out) throws IOException {
        out.write("JOIN\n");
        out.flush();
    }

    /**
     * Retrieves the text currently typed by the player from the round's calculator.
     *
     * @param game active {@link GameLogic} instance
     * @return typed text string
     */
    static String getCommitAnswer(GameLogic game) {
        return game.getCalculator().getTypedText();
    }

    /**
     * Runnable callback that closes the client socket and releases the endgame semaphore
     * when the player quits early.
     */
    static class quitConnection implements Runnable {

        /** Socket to close on exit. */
        Socket socket;

        /** Semaphore released to unblock the main client loop. */
        Semaphore end;

        /**
         * Creates a connection-closing callback bound to a socket and endgame semaphore.
         *
         * @param socketToClose client {@link Socket} to close
         * @param endGame       {@link Semaphore} released after closing the socket
         */
        quitConnection(Socket socketToClose, Semaphore endGame) {
            socket = socketToClose;
            end = endGame;
        }

        /**
         * Closes the socket if present and releases the endgame semaphore.
         */
        @Override
        public void run() {
            try {
                if (socket != null) {
                    socket.close();
                }
                end.release();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }
}