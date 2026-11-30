package Dactilo.Client;

import Dactilo.Client.ui.TerminalUi;
import java.util.Objects;
import java.util.concurrent.Semaphore;

/**
 * Gère la logique d'une manche de frappe côté client et assure la coordination entre
 * l'interface terminale, le calculateur de statistiques, la gestion clavier et la couche réseau.
 */
public class GameLogic {

    private final TypeCalculator calculator;
    private final TerminalUi ui;
    private final KeyHandler keyHandler;

    /**
     * Crée une instance de {@code GameLogic} sans texte cible initial (idéal pour démarrer en phase Lobby
     * avant de recevoir le texte du serveur).
     *
     * @param roomName      nom de la salle ou de la session affichée dans l'interface
     * @param username      pseudo du joueur local
     * @param endgame       sémaphore libéré à la fin de la saisie (peut être {@code null})
     * @param onExitNetwork action exécutée lors d'une demande de fermeture / sortie réseau (peut être {@code null})
     */
    public GameLogic(String roomName, String username, Semaphore endgame, Runnable onExitNetwork) {
        this(roomName, username, "", endgame, onExitNetwork);
    }

    /**
     * Crée une instance de {@code GameLogic} pour une manche donnée et initialise l'interface
     * ainsi que le gestionnaire de touches associé.
     *
     * @param roomName      nom de la salle ou de la session affichée dans l'interface
     * @param username      pseudo du joueur local
     * @param targetText    texte cible à saisir pendant la course
     * @param endgame       sémaphore libéré à la fin de la saisie (peut être {@code null})
     * @param onExitNetwork action exécutée lors d'une demande de fermeture / sortie réseau (peut être {@code null})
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
     * Bascule l'interface en phase d'attente ({@link TerminalUi.GamePhase#Lobby}).
     */
    public void showLobby() {
        ui.setPhase(TerminalUi.GamePhase.Lobby);
    }

    /**
     * Définit le texte cible de la manche et bascule l'interface du Lobby vers la phase de course
     * ({@link TerminalUi.GamePhase#Game}).
     *
     * @param targetText texte cible à saisir pendant la manche (non nul)
     */
    public void startGame(String targetText) {
        Objects.requireNonNull(targetText, "targetText must not be null");
        calculator.setTargetText(targetText);
        keyHandler.reset();
        ui.setPhase(TerminalUi.GamePhase.Game);
    }

    /**
     * Démarre la phase de course en passant l'interface en {@link TerminalUi.GamePhase#Game}
     * avec le texte cible déjà configuré.
     */
    public void startGame() {
        ui.setPhase(TerminalUi.GamePhase.Game);
    }

    /**
     * Enregistre le résultat final du joueur avec sa position et bascule l'interface
     * en phase de fin ({@link TerminalUi.GamePhase#Finish}).
     *
     * @param position classement final du joueur retourné par le serveur (1 = premier)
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
     * Retourne le texte actuellement saisi par le joueur via le {@link KeyHandler}.
     *
     * @return texte tapé par l'utilisateur
     */
    public String getTypedText() {
        return keyHandler.getTypedText();
    }

    /**
     * Retourne le calculateur de statistiques associé à la manche courante.
     *
     * @return moteur {@link TypeCalculator}
     */
    public TypeCalculator getCalculator() {
        return calculator;
    }

    /**
     * Retourne l'instance de l'interface terminale associée à cette logique de jeu.
     *
     * @return interface {@link TerminalUi}
     */
    public TerminalUi getUi() {
        return ui;
    }
}