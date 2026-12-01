package Dactilo.Client;

import picocli.CommandLine;

import java.io.IOException;

/**
 * Picocli subcommand responsible for configuring and launching the Dactilo terminal client
 * in either networked multiplayer mode or standalone local test mode.
 */
@CommandLine.Command(name = "client", description = "Start the client using Lanterna Tui")
public class ClientCmd implements Runnable {

    @CommandLine.Option(names = { "--host" }, defaultValue = "localhost", description = "Server address")
    private String host;

    @CommandLine.Option(names = { "--tcp-port" }, defaultValue = "1234", description = "Tcp-Port of the server")
    private int tcpPort;

    @CommandLine.Option(names = { "--user" }, defaultValue = "user-1234", description = "Player's username")
    private String username;

    @CommandLine.Option(names = { "--local" }, defaultValue = "false", description = "To run a game locally without a server")
    private boolean localTest;

    /**
     * Executes the client subcommand, starting either a local offline practice round
     * or connecting to the remote game server.
     */
    @Override
    public void run() {
        if (localTest) {
            runLocalTest();
        } else {
            Client.Start(tcpPort, host, username);
        }
    }

    /**
     * Launches an offline local round to test the terminal UI, keyboard handling,
     * and live typing metrics without a network connection.
     */
    public void runLocalTest() {
        String TEST_TARGET_TEXT = "You Opened the Race Locally nobody can beat you";
        String playerName = (username != null && !username.isBlank()) ? username : "LocalPlayer";
        GameLogic gameLogic = new GameLogic("Local-Test", playerName, null, null);
        gameLogic.showLobby();

        Thread autoStartTimer = new Thread(() -> {
            try {
                Thread.sleep(3000);
                if (gameLogic.getUi().getPhase() == Dactilo.Client.ui.TerminalUi.GamePhase.Lobby) {
                    gameLogic.startGame(TEST_TARGET_TEXT);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        autoStartTimer.setDaemon(true);
        autoStartTimer.start();

        try {
            gameLogic.getUi().start();
        } catch (IOException e) {
            throw new RuntimeException("Error while launching the local game", e);
        } finally {
            autoStartTimer.interrupt();
        }
    }
}