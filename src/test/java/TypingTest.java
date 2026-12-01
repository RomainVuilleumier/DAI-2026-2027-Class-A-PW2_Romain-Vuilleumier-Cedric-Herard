import Dactilo.Client.GameLogic;
import Dactilo.Client.KeyHandler;
import Dactilo.Client.TypeCalculator;
import Dactilo.Client.ui.TerminalUi;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import org.junit.jupiter.api.Test;

import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Local unit tests covering typing calculation logic, keyboard input handling,
 * and client-side state transitions without network dependencies or interactive terminal rendering.
 */
class TypingTest {

    /**
     * Verifies the initial state of a {@link TypeCalculator} before a round starts
     * and ensures the game is not flagged as finished while in the lobby.
     */
    @Test
    void testCalculatorInitialStateAndLobbyNotFinished() {
        TypeCalculator calculator = new TypeCalculator(null);

        assertEquals("", calculator.getTargetText());
        assertEquals("", calculator.getTypedText());
        assertEquals(0, calculator.getCurrentIndex());
        assertEquals(0.0, calculator.getProgressPercent());
        assertEquals(100.0, calculator.getAccuracyPercent());
        assertEquals(0.0, calculator.getElapsedSeconds());
        assertEquals(0.0, calculator.getWpm());
        assertFalse(calculator.isFinished());
    }

    /**
     * Verifies accuracy calculation, {@code Backspace} handling, partial and full completion,
     * and release of the endgame semaphore once the target text is matched.
     *
     * @throws InterruptedException if the sleep interval between simulated keystrokes is interrupted
     */
    @Test
    void testTypingAccuracyBackspaceAndCompletion() throws InterruptedException {
        Semaphore endgame = new Semaphore(0);
        TypeCalculator calculator = new TypeCalculator(endgame);
        calculator.setTargetText("abc");

        assertFalse(calculator.isFinished());

        calculator.onCharTyped('a');
        Thread.sleep(6);
        calculator.onCharTyped('x');
        assertEquals("ax", calculator.getTypedText());
        assertEquals(TypeCalculator.CharStatus.CORRECT, calculator.getStatusAt(0));
        assertEquals(TypeCalculator.CharStatus.WRONG, calculator.getStatusAt(1));
        assertEquals(50.0, calculator.getAccuracyPercent(), 0.01);
        assertFalse(calculator.isFinished());

        calculator.onBackspace();
        assertEquals("a", calculator.getTypedText());
        assertEquals(TypeCalculator.CharStatus.PENDING, calculator.getStatusAt(1));
        assertEquals((100.0 / 3.0), calculator.getProgressPercent(), 0.01);

        Thread.sleep(6);
        calculator.onCharTyped('b');
        Thread.sleep(6);
        calculator.onCharTyped('c');

        assertEquals("abc", calculator.getTypedText());
        assertTrue(calculator.isFinished());
        assertEquals(100.0, calculator.getProgressPercent(), 0.01);
        assertTrue(calculator.getElapsedSeconds() >= 0.0);
        assertTrue(calculator.getWpm() >= 0.0);
        assertTrue(endgame.availablePermits() >= 1);
    }

    /**
     * Verifies that {@link KeyHandler} ignores input outside active gameplay, enforces
     * debounce filtering on rapid keystrokes, and triggers exit on {@code Escape}.
     *
     * @throws InterruptedException if the sleep interval between simulated keystrokes is interrupted
     */
    @Test
    void testKeyHandlerIgnoresInputWhenGameInactiveAndAntiBounce() throws InterruptedException {
        TypeCalculator calculator = new TypeCalculator("hi", null);
        calculator.setTargetText("hi");
        AtomicBoolean exited = new AtomicBoolean(false);
        KeyHandler handler = new KeyHandler(calculator, () -> exited.set(true));

        assertFalse(handler.handleKey(KeyStroke.fromString("h"), false, false));
        assertEquals("", handler.getTypedText());
        assertEquals(0, calculator.getCurrentIndex());

        assertFalse(handler.handleKey(KeyStroke.fromString("h"), true, false));
        assertFalse(handler.handleKey(KeyStroke.fromString("i"), true, false));
        assertEquals("h", handler.getTypedText());

        Thread.sleep(6);
        assertFalse(handler.handleKey(KeyStroke.fromString("i"), true, false));
        assertEquals("hi", handler.getTypedText());
        assertTrue(calculator.isFinished());

        assertTrue(handler.handleKey(new KeyStroke(KeyType.Escape), true, false));
        assertTrue(exited.get());
    }

    /**
     * Verifies that pressing {@code Enter} triggers a return to the lobby only from the
     * finish screen ({@code finishActive = true}) without invoking network shutdown.
     *
     * @throws InterruptedException if the sleep interval between simulated keystrokes is interrupted
     */
    @Test
    void testEnterOnlyTriggersReturnLobbyOnFinishScreenWithoutExitNetwork() throws InterruptedException {
        Semaphore endgame = new Semaphore(0);
        AtomicInteger exitCalls = new AtomicInteger(0);
        GameLogic logic = new GameLogic("Local-Room", "Test", endgame, exitCalls::incrementAndGet);

        logic.showLobby();
        assertEquals(TerminalUi.GamePhase.Lobby, logic.getUi().getPhase());

        KeyHandler directHandler = new KeyHandler(
                logic.getCalculator(),
                exitCalls::incrementAndGet,
                logic::showLobby
        );
        assertFalse(directHandler.handleKey(new KeyStroke(KeyType.Enter), false, false));
        assertEquals(TerminalUi.GamePhase.Lobby, logic.getUi().getPhase());

        logic.startGame("ok");
        assertEquals(TerminalUi.GamePhase.Game, logic.getUi().getPhase());
        logic.getCalculator().onCharTyped('o');
        Thread.sleep(6);
        logic.getCalculator().onCharTyped('k');
        assertTrue(endgame.tryAcquire());

        logic.finishGame(1);
        assertEquals(TerminalUi.GamePhase.Finish, logic.getUi().getPhase());

        assertFalse(directHandler.handleKey(new KeyStroke(KeyType.Enter), false, true));
        assertEquals(TerminalUi.GamePhase.Lobby, logic.getUi().getPhase());
        assertEquals(0, exitCalls.get());
    }

    /**
     * Verifies that calling {@link GameLogic#startGame(String)} properly resets the target text,
     * cursor index, and typed input from the previous round before switching to {@code Game} phase.
     *
     * @throws InterruptedException if the sleep interval between simulated keystrokes is interrupted
     */
    @Test
    void testGameLogicStartGameResetsPreviousState() throws InterruptedException {
        GameLogic logic = new GameLogic("Room-1", "player", null, null);
        logic.startGame("first");
        logic.getCalculator().onCharTyped('f');
        Thread.sleep(6);
        logic.getCalculator().onCharTyped('i');
        assertEquals("fi", logic.getCalculator().getTypedText());

        logic.startGame("second");
        assertEquals("second", logic.getCalculator().getTargetText());
        assertEquals("", logic.getTypedText());
        assertEquals("", logic.getCalculator().getTypedText());
        assertEquals(0, logic.getCalculator().getCurrentIndex());
        assertEquals(TerminalUi.GamePhase.Game, logic.getUi().getPhase());
    }
}