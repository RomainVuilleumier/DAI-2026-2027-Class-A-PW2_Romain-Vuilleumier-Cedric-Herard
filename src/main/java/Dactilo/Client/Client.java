package Dactilo.Client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

import Dactilo.Server.*;


class Client {
    /**
     * starts a client's tcp communication
     * @param port the port to which he will try to connect
     * @param hostName the name of the host
     * @param pseudo the pseudo of the client (only visible client side and)
     */
    static void Start(int port, String hostName, String pseudo) {
        System.out.println("[Client " + pseudo + "] starting with pseudo " + pseudo);
        System.out.println("[Cliyent " + pseudo + "] connecting to " + hostName + ":" + port);
        String answer;

        try (Socket socket = new Socket(hostName, port);
             BufferedReader in =
                     new BufferedReader(
                             new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out =
                     new BufferedWriter(
                             new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            System.out.println("[Client " + pseudo + "] connected to " + hostName + ":" + port);

            while (!socket.isClosed()) {
                Join(out);
                answer = in.readLine();
                AnswerToJoin(answer, out, in);
                answer = in.readLine();

                if (answer == null || !answer.startsWith("START ")) {
                    throw new Exception("Expected START message");
                }

                System.out.println("Game started: " + answer);
                Commit(out, getCommitAnswer());
                answer = in.readLine();
                int pos = AnswerToCommit(answer, out, in);
                System.out.println("The position in the classment of the client is " + pos);
            }

            System.out.println("[Client " + pseudo + "] closing connection");
        } catch (Exception e) {
            System.out.println("[Client " + pseudo + "] exception: " + e);
        }
    }

    /**
     * Analyze the answer o the command join
     * @param input answer given
     * @param out output stream
     * @param in input stream
     * @throws Exception throw an exception in case of a very unexpected reply
     */
    private static void AnswerToJoin(String input, BufferedWriter out, BufferedReader in) throws Exception {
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
                            System.out.println("Failed to find a server, trying again");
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
    private static int AnswerToCommit(String input, BufferedWriter out, BufferedReader in) throws Exception {
        String[] parsedInput = input.split(" ");
        switch (parsedInput[0]) {
            case null:
                throw new Exception("No commands to be interpreted");
            case "REDO":
                Commit(out, getCommitAnswer());
                input = in.readLine();
                return AnswerToCommit(input, out, in);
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
                            Commit(out, getCommitAnswer());
                            input = in.readLine();
                            return AnswerToCommit(input, out, in);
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
    static String getCommitAnswer() {
        String answer = "";
        //todo implement the interaction with the cli
        return answer;
    }
}