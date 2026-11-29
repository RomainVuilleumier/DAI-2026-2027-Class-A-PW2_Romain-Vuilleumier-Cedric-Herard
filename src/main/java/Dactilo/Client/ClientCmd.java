package Dactilo.Client;

import picocli.CommandLine;

import java.io.IOException;

@CommandLine.Command(name = "client", description = "Démarre un client joueur avec interface Lanterna")
public class ClientCmd implements Runnable {

    @CommandLine.Option(names = { "--host" }, defaultValue = "localhost", description = "Adresse du serveur")
    private String host;

    @CommandLine.Option(names = { "--tcp-port" }, defaultValue = "5000", description = "Port TCP du serveur")
    private int tcpPort;

    @CommandLine.Option(names = { "--udp-port" }, defaultValue = "5001", description = "Port UDP du serveur")
    private int udpPort;

    @CommandLine.Option(names = { "--user" }, required = true, description = "Pseudo du joueur")
    private String username;

    @CommandLine.Option(names = { "--local" }, defaultValue = "false", description = "Lance une partie en local pour test")
    private boolean localTest;

    @Override
    public void run() {
        if (localTest) {
            runLocalTest();
        }
    }

    /**
     * Lance une partie locale hors réseau pour tester l'interface, les touches et les statistiques.
     */
    public void runLocalTest() {
        String TEST_TARGET_TEXT = "You Opened the Race Locally nobody can beat you";
        String playerName = (username != null && !username.isBlank()) ? username : "LocalPlayer";
        GameLogic gameLogic = new GameLogic("Local-Test", playerName, TEST_TARGET_TEXT, null);
        gameLogic.showLobby();

        Thread autoStartTimer = new Thread(() -> {
            try {
                Thread.sleep(3000);
                if (gameLogic.getUi().getPhase() == Dactilo.Client.ui.TerminalUi.GamePhase.Lobby) {
                    gameLogic.startGame();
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