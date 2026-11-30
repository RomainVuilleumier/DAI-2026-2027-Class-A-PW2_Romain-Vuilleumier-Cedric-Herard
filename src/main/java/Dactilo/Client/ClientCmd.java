package Dactilo.Client;

import picocli.CommandLine;

import java.io.IOException;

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

    @Override
    public void run() {
        if (localTest) {
            runLocalTest();
        } else {
            Client.Start(tcpPort, host, username);
        }
    }

    /**
     * Lance une partie locale hors réseau pour tester l'interface, les touches et les statistiques.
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
            throw new RuntimeException("Erreur lors du lancement de la partie locale", e);
        } finally {
            autoStartTimer.interrupt();
        }
    }
}