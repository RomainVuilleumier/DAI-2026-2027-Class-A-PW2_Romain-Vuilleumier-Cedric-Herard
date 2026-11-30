package Dactilo.Client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;

import Dactilo.Server.*;


public class Client {
    static Socket socket;
    /**
     * starts a client's tcp communication
     * @param port the port to which he will try to connect
     * @param hostName the name of the host
     * @param pseudo the pseudo of the client (only visible client side and)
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

                    System.out.println("[Client " + pseudo +"] Game started: " + answer);
                    String[] parsedInput = answer.split(" ");
                    String inputText = answer.substring(parsedInput[0].length() + 1);
                    gameLogic.startGame(inputText);

                    System.out.println("[Client " + pseudo +"] The ui started");
                    endgame.acquire();
                    if (socket.isClosed()) {
                        System.out.println("[Client " + pseudo +"]leaving the game");
                        break;
                    }
                    System.out.println("[Client " + pseudo +"]game finished");
                    Commit(out, getCommitAnswer(gameLogic));
                    answer = in.readLine();
                    int pos = AnswerToCommit(answer, out, in, gameLogic);
                    System.out.println("[Client " + pseudo +"] The position achieved by "+ pseudo +" in the game is " + pos);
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
     * Analyze the answer o the command join
     * @param input answer given
     * @param out output stream
     * @param in input stream
     * @throws Exception throw an exception in case of a very unexpected reply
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
     * Analyze the answer o the command commit
     * @param input answer given
     * @param out output stream
     * @param in input stream
     * @throws Exception throw an exception in case of a very unexpected reply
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
     * commits an answer
     * @param out output stream
     * @param textToCommit text to be commited
     * @throws IOException the writing failed
     */
    private static void Commit(BufferedWriter out, String textToCommit) throws IOException {
        out.write("COMMIT " + textToCommit + "\n");
        out.flush();
    }

    /**
     * tries to join
     * @param out output stream
     * @throws IOException the writing failed
     */
    private static void Join(BufferedWriter out) throws IOException {
        out.write("JOIN\n");
        out.flush();
    }

    /**
     * fetches the client's answer.
     */
    static String getCommitAnswer(GameLogic game) {
        return game.getCalculator().getTypedText();
    }


    static class quitConnection implements Runnable {
        Socket socket;
        Semaphore end;
        quitConnection(Socket socketToClose, Semaphore endGame) {
            socket = socketToClose;
            end = endGame;
        }
        /**
         * Runs this operation.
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