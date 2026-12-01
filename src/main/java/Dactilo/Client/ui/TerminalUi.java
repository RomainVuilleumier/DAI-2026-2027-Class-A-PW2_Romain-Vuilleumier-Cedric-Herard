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
 * Lanterna-based terminal user interface responsible for rendering the Lobby,
 * active Game race, and Finish results screens.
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
     * Display states of the terminal UI.
     */
    public enum GamePhase {
        /** Waiting room screen displayed before the race begins. */
        Lobby,
        /** Active typing race screen. */
        Game,
        /** End-of-round results screen displaying the player's rank and stats. */
        Finish
    }

    /**
     * Final statistics and server-assigned placement of the local player.
     *
     * @param position        final placement of the player ({@code 1} = first place)
     * @param wpm             final speed in words per minute
     * @param accuracyPercent final accuracy percentage
     * @param elapsedSeconds  total elapsed time in seconds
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
     * Creates a new terminal UI instance.
     *
     * @param roomName      room name displayed in the top header (must not be {@code null})
     * @param localUsername local player's username (must not be {@code null})
     * @param calculator    typing tracker and statistics engine (must not be {@code null})
     */
    public TerminalUi(String roomName, String localUsername, TypeCalculator calculator) {
        this.roomName = Objects.requireNonNull(roomName);
        this.localUsername = Objects.requireNonNull(localUsername);
        this.calculator = Objects.requireNonNull(calculator);
    }

    /**
     * Binds the key handler used to process keyboard input events.
     *
     * @param keyHandler key handler instance (must not be {@code null})
     */
    public void setKeyHandler(KeyHandler keyHandler) {
        this.keyHandler = Objects.requireNonNull(keyHandler);
    }

    /**
     * Switches the active UI display phase ({@link GamePhase#Lobby}, {@link GamePhase#Game}, or {@link GamePhase#Finish}).
     *
     * @param newPhase target phase to display (must not be {@code null})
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
     * Returns the currently active display phase.
     *
     * @return active {@link GamePhase}
     */
    public GamePhase getPhase() {
        return phase;
    }

    /**
     * Stores the final result and server-reported placement of the local player.
     *
     * @param result final statistics and ranking of the local player
     */
    public void setLocalResult(LocalResult result) {
        this.localResult = result;
        this.dirty = true;
    }

    /**
     * Initializes the Lanterna screen and starts the blocking input polling and rendering loop.
     *
     * @throws IOException if a terminal I/O error occurs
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
     * Cleanly stops the render loop and closes both the Lanterna screen and underlying terminal.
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
     * Main loop that polls keyboard events and redraws the screen according to the current phase.
     *
     * @throws IOException if an error occurs while reading input or refreshing the screen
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
     * Drains pending keystrokes from the terminal and forwards them to the {@link KeyHandler}.
     *
     * @return {@code true} if at least one keystroke was processed
     * @throws IOException if reading from the terminal fails
     */
    private boolean pollKeys() throws IOException {
        boolean hadInput = false;
        KeyStroke key;
        while ((key = screen.pollInput()) != null) {
            hadInput = true;
            if (keyHandler != null && keyHandler.handleKey(key, phase == GamePhase.Game, phase == GamePhase.Finish)) {
                running = false;
                phase = GamePhase.Finish;
                break;
            }
        }
        return hadInput;
    }

    /**
     * Pauses the render thread briefly when idle to avoid busy-waiting.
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
     * Renders the active phase, triggering a full screen redraw whenever the phase changes
     * or the terminal window is resized.
     *
     * @throws IOException if refreshing the Lanterna screen fails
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
     * Renders the waiting room screen (Lobby) featuring ASCII art and a waiting status message.
     *
     * @param graphics Lanterna text graphics context
     * @param width    terminal width in columns
     * @param height   terminal height in rows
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
                truncate("Waiting for the match to start...", width - 4), SGR.BOLD);
    }

    /**
     * Renders the header, target text, player input buffer, and live statistics bar during a race.
     *
     * @param graphics Lanterna text graphics context
     * @param width    terminal width in columns
     * @param height   terminal height in rows
     */
    private void renderGamePhase(TextGraphics graphics, int width, int height) {
        drawHeader(graphics, width, "RACE");

        graphics.setForegroundColor(TextColor.ANSI.YELLOW);
        graphics.putString(2, 2, "Text to type:");
        drawTargetText(graphics, 2, 4, width - 4, 3);

        graphics.setForegroundColor(TextColor.ANSI.YELLOW);
        graphics.putString(2, 8, "Your input:");
        drawTypedInput(graphics, 2, 10, width - 4);

        int statsRow = Math.max(12, height - 3);
        String stats = calculator.isFinished()
                ? String.format(" Finished! WPM: %.1f | Accuracy: %.1f%% | Time: %.1fs ",
                calculator.getWpm(), calculator.getAccuracyPercent(), calculator.getElapsedSeconds())
                : String.format(" WPM: %.1f | Accuracy: %.1f%% | Progress: %.1f%% | Time: %.1fs ",
                calculator.getWpm(), calculator.getAccuracyPercent(),
                calculator.getProgressPercent(), calculator.getElapsedSeconds());

        graphics.setForegroundColor(calculator.isFinished() ? TextColor.ANSI.GREEN_BRIGHT : TextColor.ANSI.WHITE_BRIGHT);
        graphics.putString(0, statsRow, truncate(stats, width), SGR.BOLD);
    }

    /**
     * Renders the end-of-round results screen displaying the local player's placement and metrics.
     *
     * @param graphics Lanterna text graphics context
     * @param width    terminal width in columns
     * @param height   terminal height in rows
     */
    private void renderFinishPhase(TextGraphics graphics, int width, int height) {
        drawHeader(graphics, width, "RESULTS");

        LocalResult result = localResult != null
                ? localResult
                : new LocalResult(1, calculator.getWpm(), calculator.getAccuracyPercent(), calculator.getElapsedSeconds());

        graphics.setForegroundColor(TextColor.ANSI.GREEN_BRIGHT);
        graphics.putString(2, 2, "Race finished — Your stats:", SGR.BOLD);

        graphics.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        graphics.putString(2, 4, truncate("Position: #" + result.position(), width - 4), SGR.BOLD);

        graphics.setForegroundColor(TextColor.ANSI.WHITE);
        graphics.putString(2, 6, truncate(String.format("WPM: %.1f", result.wpm()), width - 4));
        graphics.putString(2, 7, truncate(String.format("Accuracy: %.1f%%", result.accuracyPercent()), width - 4));
        graphics.putString(2, 8, truncate(String.format("Time: %.1fs", result.elapsedSeconds()), width - 4));
        graphics.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        graphics.putString(2, height - 4, truncate("[Enter] to Play Again", width - 16));
    }

    /**
     * Draws the top status bar shared across all three UI screens.
     *
     * @param graphics Lanterna text graphics context
     * @param width    terminal width in columns
     * @param phaseTag label identifying the active UI phase
     */
    private void drawHeader(TextGraphics graphics, int width, String phaseTag) {
        String header = String.format(" DACTILO [%s] | Room: %s | Player: %s | [Esc] Quit ",
                phaseTag, roomName, localUsername);
        graphics.setForegroundColor(TextColor.ANSI.CYAN);
        graphics.putString(0, 0, truncate(header, width), SGR.BOLD);
    }

    /**
     * Returns the current terminal dimensions while handling any pending resize events.
     *
     * @return current {@link TerminalSize}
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
     * Renders the target text with per-character color highlighting (green for correct,
     * red for incorrect, white for pending).
     *
     * @param graphics Lanterna text graphics context
     * @param startX   starting column coordinate
     * @param startY   starting row coordinate
     * @param maxWidth maximum available width in columns
     * @param maxRows  maximum available height in rows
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
     * Renders the characters typed by the player in green if accurate and red if erroneous,
     * followed by a reverse-video cursor block while typing is ongoing.
     *
     * @param graphics Lanterna text graphics context
     * @param startX   starting column coordinate
     * @param startY   starting row coordinate
     * @param maxWidth maximum available width in columns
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
     * Truncates a string to fit within a maximum column width, appending an ellipsis if shortened.
     *
     * @param s      input string
     * @param maxLen maximum allowed length
     * @return truncated string
     */
    private String truncate(String s, int maxLen) {
        if (s == null || maxLen <= 0) {
            return "";
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen - 1) + "…";
    }
}