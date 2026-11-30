package Dactilo.Client.ui;

import Dactilo.Client.KeyHandler;
import Dactilo.Client.TypeCalculator;
import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.TextGraphics;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.screen.Screen;
import com.googlecode.lanterna.screen.TerminalScreen;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;
import com.googlecode.lanterna.terminal.Terminal;

import java.io.IOException;
import java.util.Objects;

/**
 * Interface terminale Lanterna dédiée au rendu des écrans Lobby, Partie et Résultats.
 */
public class TerminalUi {

    private static final String[] LOBBY_ASCII_ART = {
            "  ____             _   _ _          ____ _   _ ____   ____  __  ____     __",
            " |  _ \\  __ _  ___| |_(_) | ___    / ___| | | |  _ \\ |  _ \\|  \\/  \\ \\   / /",
            " | | | |/ _` |/ __| __| | |/ _ \\  | |   | |_| | | | || |_) | |\\/| |\\ \\ / / ",
            " | |_| | (_| | (__| |_| | | (_) | | |___|  _  | |_| ||  _ <| |  | | \\ V /  ",
            " |____/ \\__,_|\\___|\\__|_|_|\\___/   \\____|_| |_|____(_)_| \\_\\_|  |_|  \\_/   "
    };

    private static final long IDLE_SLEEP_MS = 15L;
    private static final long STATS_REFRESH_INTERVAL_MS = 50L;

    /**
     * Phases d'affichage de l'interface.
     */
    public enum GamePhase {
        /** Écran d'attente avant le début de la partie. */
        Lobby,
        /** Écran actif de course et de saisie. */
        Game,
        /** Écran final affichant le résultat du joueur. */
        Finish
    }

    /**
     * Résultat final et classement du joueur local envoyés par le serveur.
     *
     * @param position        position finale du joueur (1 = premier)
     * @param wpm             vitesse finale en mots par minute
     * @param accuracyPercent précision finale en pourcentage
     * @param elapsedSeconds  temps total en secondes
     */
    public record LocalResult(int position, double wpm, double accuracyPercent, double elapsedSeconds) {
    }

    private final String roomName;
    private final String localUsername;
    private final TypeCalculator calculator;

    private volatile GamePhase phase = GamePhase.Lobby;
    private volatile LocalResult localResult;
    private volatile boolean running = false;
    private volatile boolean phaseChanged = true;
    private volatile boolean dirty = true;

    private KeyHandler keyHandler;
    private Terminal terminal;
    private Screen screen;

    /**
     * Crée une instance de l'interface terminale.
     *
     * @param roomName      nom de la salle affiché dans l'en-tête (non nul)
     * @param localUsername pseudo du joueur local (non nul)
     * @param calculator    moteur de suivi et de calcul des statistiques de frappe (non nul)
     */
    public TerminalUi(String roomName, String localUsername, TypeCalculator calculator) {
        this.roomName = Objects.requireNonNull(roomName);
        this.localUsername = Objects.requireNonNull(localUsername);
        this.calculator = Objects.requireNonNull(calculator);
    }

    /**
     * Associe le gestionnaire de touches utilisé pour traiter les entrées clavier.
     *
     * @param keyHandler gestionnaire de touches (non nul)
     */
    public void setKeyHandler(KeyHandler keyHandler) {
        this.keyHandler = Objects.requireNonNull(keyHandler);
    }

    /**
     * Change la phase courante de l'interface ({@link GamePhase#Lobby}, {@link GamePhase#Game} ou {@link GamePhase#Finish}).
     *
     * @param newPhase nouvelle phase à afficher (non nulle)
     */
    public void setPhase(GamePhase newPhase) {
        GamePhase next = Objects.requireNonNull(newPhase);
        if (this.phase != next) {
            this.phase = next;
            this.phaseChanged = true;
            this.dirty = true;
        }
    }

    /**
     * Retourne la phase d'affichage courante.
     *
     * @return phase active
     */
    public GamePhase getPhase() {
        return phase;
    }

    /**
     * Enregistre le résultat final et la position du joueur local reçus du serveur.
     *
     * @param result statistiques finales et rang du joueur local
     */
    public void setLocalResult(LocalResult result) {
        this.localResult = result;
        this.dirty = true;
    }

    /**
     * Initialise l'écran Lanterna et lance la boucle d'affichage et de lecture clavier.
     *
     * @throws IOException en cas d'erreur d'entrée/sortie sur le terminal
     */
    public void start() throws IOException {
        DefaultTerminalFactory factory = new DefaultTerminalFactory();
        this.terminal = factory.createTerminal();
        this.screen = new TerminalScreen(terminal);
        this.screen.startScreen();
        this.screen.setCursorPosition(null);
        this.running = true;
        this.phaseChanged = true;
        this.dirty = true;

        try {
            inputAndRenderLoop();
        } finally {
            close();
        }
    }

    /**
     * Ferme proprement l'écran et le terminal Lanterna.
     */
    public void close() {
        running = false;
        phase = GamePhase.Finish;
        try {
            if (screen != null) {
                screen.close();
            }
        } catch (IOException ignored) {
        }
        try {
            if (terminal != null) {
                terminal.close();
            }
        } catch (IOException ignored) {
        }
    }

    /**
     * Boucle principale qui traite les événements clavier et redessine l'écran selon la phase courante.
     *
     * @throws IOException en cas d'erreur lors du rendu ou de la lecture
     */
    private void inputAndRenderLoop() throws IOException {
        long lastRenderMs = 0L;

        while (running) {
            boolean hadInput = pollKeys();
            if (!running) {
                break;
            }

            long nowMs = System.currentTimeMillis();
            boolean liveGameTick = phase == GamePhase.Game && (nowMs - lastRenderMs) >= STATS_REFRESH_INTERVAL_MS;

            if (phaseChanged || dirty || hadInput || liveGameTick) {
                renderCurrentPhase();
                lastRenderMs = System.currentTimeMillis();
                dirty = false;
            } else {
                sleepQuietly();
            }
        }
    }

    /**
     * Vide les touches en attente et les transmet au {@link KeyHandler}.
     *
     * @return {@code true} si au moins une touche a été reçue
     * @throws IOException en cas d'erreur de lecture clavier
     */
    private boolean pollKeys() throws IOException {
        boolean hadInput = false;
        KeyStroke key;
        while ((key = screen.pollInput()) != null) {
            hadInput = true;
            if (keyHandler != null && keyHandler.handleKey(key, phase == GamePhase.Game,phase == GamePhase.Finish)) {
                running = false;
                phase = GamePhase.Finish;
                break;
            }
        }
        return hadInput;
    }

    /**
     * Met le thread en pause pendant la durée indiquée sans propager d'interruption.
     */
    private void sleepQuietly() {
        try {
            Thread.sleep(TerminalUi.IDLE_SLEEP_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }

    /**
     * Effectue le rendu de la phase courante en forçant un rafraîchissement complet
     * lors d'un changement de phase ou d'un redimensionnement.
     *
     * @throws IOException en cas d'erreur lors du rafraîchissement de l'écran
     */
    private void renderCurrentPhase() throws IOException {
        boolean fullRedraw = phaseChanged;
        if (phaseChanged) {
            phaseChanged = false;
            screen.clear();
        }

        TerminalSize size = getTerminalSize();
        int width = size.getColumns();
        int height = size.getRows();

        TextGraphics graphics = screen.newTextGraphics();
        graphics.setBackgroundColor(TextColor.ANSI.BLACK);
        graphics.fill(' ');

        switch (phase) {
            case Lobby -> renderLobbyPhase(graphics, width, height);
            case Game -> renderGamePhase(graphics, width, height);
            case Finish -> renderFinishPhase(graphics, width, height);
        }

        screen.refresh(fullRedraw ? Screen.RefreshType.COMPLETE : Screen.RefreshType.DELTA);
    }

    /**
     * Dessine l'écran d'attente (Lobby) avec l'ASCII art et le message d'attente.
     */
    private void renderLobbyPhase(TextGraphics graphics, int width, int height) {
        drawHeader(graphics, width, "LOBBY");

        graphics.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        int row = 2;
        for (String line : LOBBY_ASCII_ART) {
            if (row >= height - 4) {
                break;
            }
            graphics.putString(2, row++, truncate(line, width - 4), SGR.BOLD);
        }

        graphics.setForegroundColor(TextColor.ANSI.YELLOW);
        graphics.putString(2, Math.min(row + 2, height - 3),
                truncate("En attente du début de la partie...", width - 4), SGR.BOLD);
    }

    /**
     * Dessine l'en-tête, le texte cible, la saisie du joueur et la barre de statistiques pendant la partie.
     */
    private void renderGamePhase(TextGraphics graphics, int width, int height) {
        drawHeader(graphics, width, "COURSE");

        graphics.setForegroundColor(TextColor.ANSI.YELLOW);
        graphics.putString(2, 2, "Texte à taper :");
        drawTargetText(graphics, 2, 4, width - 4, 3);

        graphics.setForegroundColor(TextColor.ANSI.YELLOW);
        graphics.putString(2, 8, "Ta saisie :");
        drawTypedInput(graphics, 2, 10, width - 4);

        int statsRow = Math.max(12, height - 3);
        String stats = calculator.isFinished()
                ? String.format(" Terminé ! WPM: %.1f | Précision: %.1f%% | Temps: %.1fs ",
                calculator.getWpm(), calculator.getAccuracyPercent(), calculator.getElapsedSeconds())
                : String.format(" WPM: %.1f | Précision: %.1f%% | Progression: %.1f%% | Temps: %.1fs ",
                calculator.getWpm(), calculator.getAccuracyPercent(),
                calculator.getProgressPercent(), calculator.getElapsedSeconds());

        graphics.setForegroundColor(calculator.isFinished() ? TextColor.ANSI.GREEN_BRIGHT : TextColor.ANSI.WHITE_BRIGHT);
        graphics.putString(0, statsRow, truncate(stats, width), SGR.BOLD);
    }

    /**
     * Dessine l'écran de fin avec les statistiques et la position du joueur local.
     */
    private void renderFinishPhase(TextGraphics graphics, int width, int height) {
        drawHeader(graphics, width, "RÉSULTATS");

        LocalResult result = localResult != null
                ? localResult
                : new LocalResult(1, calculator.getWpm(), calculator.getAccuracyPercent(), calculator.getElapsedSeconds());

        graphics.setForegroundColor(TextColor.ANSI.GREEN_BRIGHT);
        graphics.putString(2, 2, "Partie terminée — Tes statistiques :", SGR.BOLD);

        graphics.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        graphics.putString(2, 4, truncate("Position : #" + result.position(), width - 4), SGR.BOLD);

        graphics.setForegroundColor(TextColor.ANSI.WHITE);
        graphics.putString(2, 6, truncate(String.format("WPM : %.1f", result.wpm()), width - 4));
        graphics.putString(2, 7, truncate(String.format("Précision : %.1f%%", result.accuracyPercent()), width - 4));
        graphics.putString(2, 8, truncate(String.format("Temps : %.1fs", result.elapsedSeconds()), width - 4));
        graphics.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        graphics.putString(2, height-4, truncate("[Enter] pour Rejouer", width - 16));
    }

    /**
     * Dessine la barre d'en-tête commune aux trois écrans.
     *
     * @param graphics contexte graphique Lanterna
     * @param width    largeur du terminal
     * @param phaseTag libellé de la phase courante
     */
    private void drawHeader(TextGraphics graphics, int width, String phaseTag) {
        String header = String.format(" DACTILO [%s] | Salle: %s | Joueur: %s | [Echap] Quitter ",
                phaseTag, roomName, localUsername);
        graphics.setForegroundColor(TextColor.ANSI.CYAN);
        graphics.putString(0, 0, truncate(header, width), SGR.BOLD);
    }

    /**
     * Retourne la taille courante du terminal en gérant les redimensionnements.
     *
     * @return dimensions du terminal
     */
    private TerminalSize getTerminalSize() {
        TerminalSize size = screen.doResizeIfNecessary();
        if (size != null) {
            phaseChanged = true;
            return size;
        }
        return screen.getTerminalSize();
    }

    /**
     * Affiche le texte cible en colorant chaque caractère selon son état (vert, rouge ou en attente).
     *
     * @param graphics contexte graphique Lanterna
     * @param startX   colonne de départ d'affichage
     * @param startY   ligne de départ d'affichage
     * @param maxWidth largeur maximale disponible
     * @param maxRows  nombre de lignes maximal disponible
     */
    private void drawTargetText(TextGraphics graphics, int startX, int startY, int maxWidth, int maxRows) {
        if (maxWidth <= 0 || maxRows <= 0) {
            return;
        }

        String text = calculator.getTargetText();
        int x = startX;
        int y = startY;

        for (int i = 0; i < text.length(); i++) {
            if (x >= startX + maxWidth) {
                x = startX;
                y++;
                if (y >= startY + maxRows) {
                    break;
                }
            }

            char ch = text.charAt(i);
            TypeCalculator.CharStatus status = calculator.getStatusAt(i);

            TextColor fg = switch (status) {
                case CORRECT -> TextColor.ANSI.GREEN;
                case WRONG -> TextColor.ANSI.RED;
                case PENDING -> TextColor.ANSI.WHITE;
            };

            graphics.setForegroundColor(fg);
            graphics.putString(x, y, String.valueOf(ch));
            x++;
        }
    }

    /**
     * Affiche les caractères saisis par le joueur en vert si corrects et en rouge si faux.
     *
     * @param graphics contexte graphique Lanterna
     * @param startX   colonne de départ d'affichage de la saisie
     * @param startY   ligne de départ d'affichage de la saisie
     * @param maxWidth largeur maximale disponible
     */
    private void drawTypedInput(TextGraphics graphics, int startX, int startY, int maxWidth) {
        if (maxWidth <= 0) {
            return;
        }

        String typed = keyHandler != null ? keyHandler.getTypedText() : "";
        int limit = Math.min(typed.length(), maxWidth);

        for (int i = 0; i < limit; i++) {
            char ch = typed.charAt(i);
            TypeCalculator.CharStatus status = i < calculator.getTargetText().length()
                    ? calculator.getStatusAt(i)
                    : TypeCalculator.CharStatus.WRONG;
            graphics.setForegroundColor(status == TypeCalculator.CharStatus.CORRECT
                    ? TextColor.ANSI.GREEN
                    : TextColor.ANSI.RED);
            graphics.putString(startX + i, startY, String.valueOf(ch));
        }

        if (!calculator.isFinished() && limit < maxWidth) {
            graphics.setForegroundColor(TextColor.ANSI.WHITE);
            graphics.putString(startX + limit, startY, " ", SGR.REVERSE);
        }
    }

    /**
     * Tronque une chaîne à la longueur maximale en ajoutant une ellipse si nécessaire.
     *
     * @param s      chaîne d'entrée
     * @param maxLen longueur maximale autorisée
     * @return chaîne tronquée
     */
    private String truncate(String s, int maxLen) {
        if (s == null || maxLen <= 0) {
            return "";
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen - 1) + "…";
    }
}