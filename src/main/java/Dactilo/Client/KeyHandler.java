package Dactilo.Client;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;

import java.util.Objects;

/**
 * Handles keyboard input during gameplay and updates both the local input buffer
 * and the {@link TypeCalculator}.
 */
public class KeyHandler {

    /**
     * Callback invoked when the user requests to exit the application.
     */
    @FunctionalInterface
    public interface ExitListener {
        /**
         * Triggers the exit sequence.
         */
        void onExit();
    }

    /**
     * Callback invoked when the user requests to return to the lobby from the finish screen.
     */
    @FunctionalInterface
    public interface LobbyListener {
        /**
         * Triggers the transition back to the lobby.
         */
        void onReturnLobby();
    }

    private static final long MIN_KEYSTROKE_INTERVAL_NANOS = 4_000_000L;

    private final TypeCalculator calculator;
    private final ExitListener exitListener;
    private final LobbyListener lobbyListener;
    private final StringBuilder typedInput = new StringBuilder();

    private long lastCharNanos = 0L;

    /**
     * Creates a key handler bound to a typing calculator and an exit listener.
     *
     * @param calculator   typing tracker and statistics engine (must not be {@code null})
     * @param exitListener listener invoked when exit is requested (must not be {@code null})
     */
    public KeyHandler(TypeCalculator calculator, ExitListener exitListener) {
        this(calculator, exitListener, null);
    }

    /**
     * Creates a key handler bound to a typing calculator, an exit listener, and a lobby return listener.
     *
     * @param calculator    typing tracker and statistics engine (must not be {@code null})
     * @param exitListener  listener invoked when exit is requested (must not be {@code null})
     * @param lobbyListener listener invoked when returning to the lobby from the finish screen (may be {@code null})
     */
    public KeyHandler(TypeCalculator calculator, ExitListener exitListener, LobbyListener lobbyListener) {
        this.calculator = Objects.requireNonNull(calculator);
        this.exitListener = Objects.requireNonNull(exitListener);
        this.lobbyListener = lobbyListener;
    }

    /**
     * Clears the local input buffer and resets keystroke debounce timing for a new round.
     */
    public synchronized void reset() {
        typedInput.setLength(0);
        lastCharNanos = 0L;
    }

    /**
     * Processes a keystroke received from the terminal.
     *
     * @param key        captured keystroke (may be {@code null})
     * @param gameActive {@code true} if the game phase is currently active, {@code false} otherwise
     * @return {@code true} if an exit was requested, {@code false} otherwise
     */
    public synchronized boolean handleKey(KeyStroke key, boolean gameActive) {
        return handleKey(key, gameActive, false);
    }

    /**
     * Processes a keystroke received from the terminal while accounting for the finish screen state.
     *
     * @param key          captured keystroke (may be {@code null})
     * @param gameActive   {@code true} if the game phase is currently active, {@code false} otherwise
     * @param finishActive {@code true} if the finish screen is currently displayed, {@code false} otherwise
     * @return {@code true} if an exit was requested, {@code false} otherwise
     */
    public synchronized boolean handleKey(KeyStroke key, boolean gameActive, boolean finishActive) {
        if (key == null) {
            return false;
        }
        if (key.getKeyType() == KeyType.EOF || key.getKeyType() == KeyType.Escape) {
            exitListener.onExit();
            return true;
        }
        if (!gameActive) {
            if (finishActive && key.getKeyType() == KeyType.Enter && calculator.isFinished() && lobbyListener != null) {
                lobbyListener.onReturnLobby();
            }
            return false;
        }
        if (calculator.isFinished()) {
            return false;
        }
        if (key.getKeyType() == KeyType.Backspace) {
            handleBackspace();
            return false;
        }
        if (key.getKeyType() == KeyType.Character && key.getCharacter() != null) {
            handleCharacter(key.getCharacter());
        }
        return false;
    }

    /**
     * Deletes the last character from the local input buffer and notifies the calculator.
     */
    private void handleBackspace() {
        if (calculator.getCurrentIndex() > 0 && !typedInput.isEmpty()) {
            typedInput.deleteCharAt(typedInput.length() - 1);
        }
        calculator.onBackspace();
    }

    /**
     * Validates and records a typed character if it passes the minimum keystroke interval filter.
     *
     * @param c character typed by the user
     */
    private void handleCharacter(char c) {
        long now = System.nanoTime();
        if (lastCharNanos > 0L && (now - lastCharNanos) < MIN_KEYSTROKE_INTERVAL_NANOS) {
            return;
        }
        lastCharNanos = now;

        if (!Character.isISOControl(c) && Character.isDefined(c)) {
            calculator.onCharTyped(c);
            typedInput.append(c);
        }
    }

    /**
     * Returns all characters currently typed by the user.
     *
     * @return typed text string
     */
    public synchronized String getTypedText() {
        return typedInput.toString();
    }
}