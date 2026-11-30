package Dactilo.Client;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;

import java.util.Objects;

/**
 * Gère les entrées clavier pendant la partie et met à jour la saisie ainsi que le calculateur.
 */
public class KeyHandler {

    /**
     * Callback invoqué lorsque l'utilisateur demande à quitter.
     */
    @FunctionalInterface
    public interface ExitListener {
        /**
         * Déclenche la procédure de sortie.
         */
        void onExit();
    }

    /**
     * Callback invoqué lorsque l'utilisateur demande un retour au lobby depuis l'écran de fin.
     */
    @FunctionalInterface
    public interface LobbyListener {
        /**
         * Déclenche le retour au lobby.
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
     * Crée un gestionnaire de touches lié au calculateur et aux écouteurs d'action.
     *
     * @param calculator   moteur de suivi et de calcul de frappe (non nul)
     * @param exitListener écouteur appelé en cas de demande de sortie (non nul)
     */
    public KeyHandler(TypeCalculator calculator, ExitListener exitListener) {
        this(calculator, exitListener, null);
    }

    /**
     * Crée un gestionnaire de touches lié au calculateur, à l'écouteur de sortie et au retour lobby.
     *
     * @param calculator    moteur de suivi et de calcul de frappe (non nul)
     * @param exitListener  écouteur appelé en cas de demande de sortie (non nul)
     * @param lobbyListener écouteur appelé lors d'un retour au lobby depuis l'écran de fin (peut être {@code null})
     */
    public KeyHandler(TypeCalculator calculator, ExitListener exitListener, LobbyListener lobbyListener) {
        this.calculator = Objects.requireNonNull(calculator);
        this.exitListener = Objects.requireNonNull(exitListener);
        this.lobbyListener = lobbyListener;
    }

    /**
     * Réinitialise le buffer de saisie locale pour une nouvelle manche.
     */
    public synchronized void reset() {
        typedInput.setLength(0);
        lastCharNanos = 0L;
    }

    /**
     * Traite une frappe clavier reçue depuis le terminal.
     *
     * @param key        touche interceptée (peut être {@code null})
     * @param gameActive {@code true} si la phase de jeu est active, {@code false} sinon
     * @return {@code true} si la sortie a été demandée, {@code false} sinon
     */
    public synchronized boolean handleKey(KeyStroke key, boolean gameActive) {
        return handleKey(key, gameActive, false);
    }

    /**
     * Traite une frappe clavier reçue depuis le terminal en tenant compte de l'écran de fin.
     *
     * @param key          touche interceptée (peut être {@code null})
     * @param gameActive   {@code true} si la phase de jeu est active, {@code false} sinon
     * @param finishActive {@code true} si l'écran de fin est actif, {@code false} sinon
     * @return {@code true} si la sortie a été demandée, {@code false} sinon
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

    private void handleBackspace() {
        if (calculator.getCurrentIndex() > 0 && !typedInput.isEmpty()) {
            typedInput.deleteCharAt(typedInput.length() - 1);
        }
        calculator.onBackspace();
    }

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
     * Retourne l'ensemble des caractères actuellement saisis par l'utilisateur.
     *
     * @return texte saisi
     */
    public synchronized String getTypedText() {
        return typedInput.toString();
    }
}