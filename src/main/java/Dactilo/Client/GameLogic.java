package Dactilo.Client;

import Dactilo.Client.ui.TerminalUi;
import java.util.Objects;
import java.util.concurrent.Semaphore;

/**
 * Manages client-side game round logic and coordinates interactions between
 * the terminal UI, typing statistics calculator, keyboard handler, and network layer.
 */
public class GameLogic {

    private final TypeCalculator calculator;
    private final TerminalUi ui;
    private final KeyHandler keyHandler;

    /**
     * Creates a {@code GameLogic} instance without an initial target text (suitable for starting
     * in the lobby phase before receiving the prompt from the server).
     *
     * @param roomName      name of the room or session displayed in the UI
     * @param username      local player's username
     * @param endgame       semaphore released upon completing the target text (may be {@code null})
     * @param onExitNetwork callback invoked when requesting network shutdown/exit (may be {@code null})
     */
    public GameLogic(String roomName, String username, Semaphore endgame, Runnable onExitNetwork) {
        this(roomName, username, "", endgame, onExitNetwork);
    }

    /**
     * Creates a {@code GameLogic} instance for a given round and initializes both
     * the terminal UI and its associated key handler.
     *
     * @param roomName      name of the room or session displayed in the UI
     * @param username      local player's username
     * @param targetText    target text to be typed during the race
     * @param endgame       semaphore released upon completing the target text (may be {@code null})
     * @param onExitNetwork callback invoked when requesting network shutdown/exit (may be {@code null})
     */
    public GameLogic(String roomName, String username, String targetText, Semaphore endgame, Runnable onExitNetwork) {
        this.calculator = new TypeCalculator(targetText, endgame);
        this.ui = new TerminalUi(roomName, username, calculator);

        this.keyHandler = new KeyHandler(
                calculator,
                () -> {
                    ui.close();
                    if (onExitNetwork != null) {
                        onExitNetwork.run();
                    }
                },
                ui::close
        );
        this.ui.setKeyHandler(keyHandler);
    }

    /**
     * Switches the terminal UI to the waiting phase ({@link TerminalUi.GamePhase#Lobby}).
     */
    public void showLobby() {
        ui.setPhase(TerminalUi.GamePhase.Lobby);
    }

    /**
     * Sets the target text for the round and transitions the UI from the lobby
     * to the active race phase ({@link TerminalUi.GamePhase#Game}).
     *
     * @param targetText target text to type during the round (must not be {@code null})
     */
    public void startGame(String targetText) {
        Objects.requireNonNull(targetText, "targetText must not be null");
        calculator.setTargetText(targetText);
        keyHandler.reset();
        ui.setPhase(TerminalUi.GamePhase.Game);
    }

    /**
     * Starts the race phase by transitioning the UI to {@link TerminalUi.GamePhase#Game}
     * using the already configured target text.
     */
    public void startGame() {
        ui.setPhase(TerminalUi.GamePhase.Game);
    }

    /**
     * Records the player's final placement and transitions the UI to the end-of-round
     * screen ({@link TerminalUi.GamePhase#Finish}).
     *
     * @param position final ranking returned by the server ({@code 1} = first place)
     */
    public void finishGame(int position) {
        ui.setLocalResult(new TerminalUi.LocalResult(
                position,
                calculator.getWpm(),
                calculator.getAccuracyPercent(),
                calculator.getElapsedSeconds()
        ));
        ui.setPhase(TerminalUi.GamePhase.Finish);
    }

    /**
     * Returns the text currently typed by the player via the {@link KeyHandler}.
     *
     * @return current user input string
     */
    public String getTypedText() {
        return keyHandler.getTypedText();
    }

    /**
     * Returns the typing statistics calculator associated with the current round.
     *
     * @return {@link TypeCalculator} instance
     */
    public TypeCalculator getCalculator() {
        return calculator;
    }

    /**
     * Returns the terminal UI instance bound to this game logic controller.
     *
     * @return {@link TerminalUi} instance
     */
    public TerminalUi getUi() {
        return ui;
    }
}