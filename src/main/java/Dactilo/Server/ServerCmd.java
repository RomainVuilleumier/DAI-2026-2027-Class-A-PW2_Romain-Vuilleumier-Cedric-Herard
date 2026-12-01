package Dactilo.Server;

import picocli.CommandLine;

/**
 * Picocli subcommand responsible for configuring and starting the Dactilo TCP game server.
 */
@CommandLine.Command(name = "server", description = "Start The Game Server")
public class ServerCmd implements Runnable {

        @CommandLine.Option(names = { "--tcp-port" }, defaultValue = "1234", description = "TCP Port")
        private int tcpPort;

        @CommandLine.Option(names = { "--maxLobbies" }, defaultValue = "10", description = "Maximum number of game lobbies handled by the server")
        private int maxLobbies;

        @CommandLine.Option(names = { "--playerperlobby" }, defaultValue = "10", description = "Maximum number of players inside a lobby")
        private int maxPlayers;

        @CommandLine.Option(names = { "--textfile" }, defaultValue = "src/main/resources/dactilo.txt", description = "Path to text file to send to the clients")
        private String TextFile;

        /**
         * Starts the server using the parsed CLI options.
         */
        @Override
        public void run() {
                Server.Start(tcpPort, maxLobbies, maxPlayers, TextFile);
        }
}
