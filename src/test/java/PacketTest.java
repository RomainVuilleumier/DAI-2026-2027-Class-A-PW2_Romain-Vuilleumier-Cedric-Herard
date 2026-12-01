import Dactilo.Client.GameLogic;
import Dactilo.Server.GameData;
import Dactilo.Server.Server;
import Dactilo.Client.Client;
import Dactilo.Server.SimplePair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * unit test suite verifying the parsing and handling of TCP application
 * protocol packets exchanged between the client and the typing server.
 * <p>
 * Covers standard error responses ({@code ERROR 1} through {@code ERROR 3}),
 * command-specific errors ({@code ERROR 4}), and the full game lifecycle
 * ({@code JOIN}, {@code COMMIT}, {@code REDO}, {@code RESULT}).
 * </p>
 */
public class PacketTest {

    /** Server response for an unknown command or an invalid/missing parameter. */
    private static final String NOT_A_COMMAND = "ERROR 1";

    /** Server response for a known command with an invalid format or wrong arguments. */
    private static final String WRONG_FORMAT = "ERROR 2";

    /** Server response for a known command sent at the wrong time in the protocol flow. */
    private static final String WRONG_MOMENT = "ERROR 3";

    /** Server response when a specific command fails (e.g., all game lobbies are full). */
    private static final String COMMAND_FAILED = "ERROR 4";

    /** Temporary directory managed by JUnit for simulated input/output streams. */
    @TempDir
    File tempDir;

    /** UTF-8 writer connected to the simulated input file ({@code in}). */
    BufferedWriter outinput = new BufferedWriter(new FileWriter(new File(tempDir, "in"), StandardCharsets.UTF_8));

    /** UTF-8 reader connected to the simulated input file ({@code in}). */
    BufferedReader input = new BufferedReader(new FileReader(new File(tempDir, "in"), StandardCharsets.UTF_8));

    /** UTF-8 writer connected to the simulated output file ({@code out}). */
    BufferedWriter output = new BufferedWriter(new FileWriter(new File(tempDir, "out"), StandardCharsets.UTF_8));

    /** UTF-8 reader connected to the simulated output file ({@code out}). */
    BufferedReader inoutput = new BufferedReader(new FileReader(new File(tempDir, "out"), StandardCharsets.UTF_8));

    /**
     * Initializes temporary UTF-8 input and output streams for packet testing.
     *
     * @throws IOException if creating or opening the temporary files fails
     */
    public PacketTest() throws IOException {
    }

    /**
     * Verifies that the server command interpreter returns {@code null}
     * when the incoming message is {@code null} (client disconnection).
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerDeconnectionReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        assertNull(handler.commandInterpreter(null, "something expected"));
    }

    /**
     * Verifies that the server replies with {@code ERROR 1} upon receiving an unknown command.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerNotACommandReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null, new GameData("something expected", 1));
        assertEquals(NOT_A_COMMAND, handler.commandInterpreter("unknown command", "something expected").getFirst());
    }

    /**
     * Verifies that the server replies with {@code ERROR 2} when a {@code JOIN} command
     * contains unexpected extra arguments.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerJoinWithUnknownReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null, new GameData("something expected", 1));
        assertEquals(WRONG_FORMAT, handler.commandInterpreter("JOIN with unknown thing after", "something expected").getFirst());
    }

    /**
     * Verifies that the server replies with {@code ERROR 4} when a client attempts to join
     * a game while no lobbies are available.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerNoServersReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = null;
        GameData.resetQueue();
        assertEquals(COMMAND_FAILED, handler.commandInterpreter("JOIN", null).getFirst());
    }

    /**
     * Verifies that a valid {@code JOIN} command returns {@code OK} when a lobby is available.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerSimpleJoinReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        new GameData("something expected", 1);
        assertEquals("OK", handler.commandInterpreter("JOIN", "something expected").getFirst());
    }

    /**
     * Verifies that the server replies with {@code ERROR 2} when a {@code COMMIT} command
     * is sent without any accompanying text.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerCommitEmptyReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null, new GameData("something expected", 1));
        assertEquals(WRONG_FORMAT, handler.commandInterpreter("COMMIT", "something expected").getFirst());
    }

    /**
     * Verifies that protocol keywords are case-sensitive and that lowercase commands
     * (e.g., {@code commit}) result in {@code ERROR 1}.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerMinusculeCommandReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null, new GameData("something expected", 1));
        assertEquals(NOT_A_COMMAND, handler.commandInterpreter("commit", "something expected").getFirst());
    }

    /**
     * Verifies that the server replies with {@code ERROR 3} if a client sends {@code JOIN}
     * while already assigned to a game lobby.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerJoinWrongMomentReplyReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null, new GameData("something expected", 1));
        assertEquals(WRONG_MOMENT, handler.commandInterpreter("JOIN", "something expected").getFirst());
    }

    /**
     * Verifies that the server replies with {@code REDO} when the text submitted via {@code COMMIT}
     * does not match the expected target text for the active game.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerCommitWrongTextReplyReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(0, new GameData("something expected", 1));
        handler.currentGame.getSecond().startGame();
        assertEquals("REDO", handler.commandInterpreter("COMMIT SomeThing false", "something expected").getFirst());
    }

    /**
     * Verifies that the server replies with {@code RESULT 1} when the text submitted via {@code COMMIT}
     * matches the expected target text exactly.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ServerCorrectCommitReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(0, new GameData("something expected", 1));
        handler.currentGame.getSecond().startGame();
        assertEquals("RESULT 1", handler.commandInterpreter("COMMIT something expected", "something expected").getFirst());
    }

    /**
     * Verifies client behavior upon receiving {@code OK} in response to {@code JOIN}:
     * no additional message is immediately written to the output stream.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ClientJoinedReplyTest() throws Exception {
        Client.AnswerToJoin("OK", output, input);
        assertNull(inoutput.readLine());
    }

    /**
     * Verifies that the client retries sending {@code JOIN} after receiving {@code ERROR 4}
     * and subsequently reads an {@code OK} response from the input stream.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ClientRejoinReplyTest() throws Exception {
        outinput.write("OK\n");
        outinput.flush();
        Client.AnswerToJoin("ERROR 4", output, input);
        assertEquals("JOIN", inoutput.readLine());
    }

    /**
     * Verifies that the client sends a new {@code COMMIT} message containing the typed text
     * when receiving {@code REDO} from the server.
     *
     * @throws Exception if an unexpected error occurs during test execution
     */
    @Test
    void ClientAnswerToCommitWithWrongCommandReplyTest() throws Exception {
        GameLogic logic = new GameLogic("Room-1", "player", null, null);
        logic.startGame("fi");
        logic.getCalculator().onCharTyped('f');
        Thread.sleep(6);
        logic.getCalculator().onCharTyped('i');
        outinput.write("RESULT 1\n");
        outinput.flush();
        Client.AnswerToCommit("REDO", output, input, logic);
        assertEquals("COMMIT fi", inoutput.readLine());
    }
}