package protocol;

import Dactilo.Client.GameLogic;
import Dactilo.Client.ui.TerminalUi;
import Dactilo.Server.GameData;
import Dactilo.Server.Server;
import Dactilo.Client.Client;
import Dactilo.Server.SimplePair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

public class PacketTest {
    private static final String NOT_A_COMMAND = "ERROR 1";
    private static final String WRONG_FORMAT = "ERROR 2";
    private static final String WRONG_MOMENT = "ERROR 3";
    private static final String COMMAND_FAILED = "ERROR 4";

    @TempDir
    File tempDir;

    BufferedWriter outinput = new BufferedWriter(new FileWriter(new File(tempDir,"in"), StandardCharsets.UTF_8));
    BufferedReader input = new BufferedReader(new FileReader(new File(tempDir,"in"), StandardCharsets.UTF_8));
    BufferedWriter output = new BufferedWriter(new FileWriter(new File(tempDir,"out"), StandardCharsets.UTF_8));
    BufferedReader inoutput = new BufferedReader(new FileReader(new File(tempDir,"out"), StandardCharsets.UTF_8));

    public PacketTest() throws IOException {
    }


    @Test
    void ServerDeconnectionReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        assertNull(handler.commandInterpreter(null, "something expected"));
    }


    @Test
    void ServerNotACommandReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null,new GameData("something expected",1));
        assertEquals(NOT_A_COMMAND,handler.commandInterpreter("unknown command", "something expected").getFirst());
    }
    @Test
    void ServerJoinWithUnknownReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null,new GameData("something expected",1));
        assertEquals(WRONG_FORMAT,handler.commandInterpreter("JOIN with unknown thing after", "something expected").getFirst());
    }
    @Test
    void ServerNoServersReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = null;
        GameData.resetQueue();
        assertEquals(COMMAND_FAILED,handler.commandInterpreter("JOIN", null).getFirst());
    }
    @Test
    void ServerSimpleJoinReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        new GameData("something expected",1);
        assertEquals("OK",handler.commandInterpreter("JOIN", "something expected").getFirst());
    }
    @Test
    void ServerCommitEmptyReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null,new GameData("something expected",1));
        assertEquals(WRONG_FORMAT,handler.commandInterpreter("COMMIT", "something expected").getFirst());
    }
    @Test
    void ServerMinusculeCommandReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null,new GameData("something expected",1));
        assertEquals(NOT_A_COMMAND,handler.commandInterpreter("commit", "something expected").getFirst());
    }
    @Test
    void ServerJoinWrongMomentReplyReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(null,new GameData("something expected",1));
        assertEquals(WRONG_MOMENT,handler.commandInterpreter("JOIN", "something expected").getFirst());
    }
    @Test
    void ServerCommitWrongTextReplyReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(0,new GameData("something expected",1));
        handler.currentGame.getSecond().startGame();
        assertEquals("REDO",handler.commandInterpreter("COMMIT SomeThing false", "something expected").getFirst());
    }
    @Test
    void ServerCorrectCommitReplyTest() throws Exception {
        Server.ClientHandler handler = new Server.ClientHandler(null);
        handler.currentGame = new SimplePair<>(0,new GameData("something expected",1));
        handler.currentGame.getSecond().startGame();
        assertEquals("RESULT 1",handler.commandInterpreter("COMMIT something expected", "something expected").getFirst());
    }

    @Test
    void ClientJoinedReplyTest() throws Exception {
        Client.AnswerToJoin("OK",output,input);
        assertNull(inoutput.readLine());
    }

    @Test
    void ClientRejoinReplyTest() throws Exception {
        outinput.write("OK\n");
        outinput.flush();
        Client.AnswerToJoin("ERROR 4",output,input);
        assertEquals("JOIN", inoutput.readLine());
    }

    @Test
    void ClientAnswerToCommitWithWrongCommandReplyTest() throws Exception {
        GameLogic logic = new GameLogic("Room-1", "player", null, null);
        logic.startGame("fi");
        logic.getCalculator().onCharTyped('f');
        Thread.sleep(6);
        logic.getCalculator().onCharTyped('i');
        outinput.write("RESULT 1\n");
        outinput.flush();
        Client.AnswerToCommit("REDO",output,input,logic);
        assertEquals("COMMIT fi", inoutput.readLine());
    }
    /*
    @Test
    void ClientCommitReplyTest() throws Exception {
        outinput.write("RESULT 1\n");
        Client.AnswerToJoin("REDO",output,input);
        assertEquals("RESULT 1", inoutput.readLine());
    }

    @Test
    void ClientCommitReplyTest() throws Exception {
        outinput.write("unknown command\n");
        Client.AnswerToJoin("",output,input);
        assertEquals("RESULT 1", inoutput.readLine());
    }
    @Test
    void ClientCommitReplyTest() throws Exception {
        outinput.write("unknown command\n");
        Client.AnswerToJoin("",output,input);
        assertEquals("RESULT 1", inoutput.readLine());
    }

     */





}
