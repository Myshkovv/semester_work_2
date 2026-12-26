package org.example;

import org.example.application.ConnectionService;
import org.example.net.GameClient;
import org.example.net.GameServer;
import org.example.presentation.GamePresenter;
import org.example.ui.GameWindow;

import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            GameWindow window = new GameWindow(GameClient.DEFAULT_PORT);
            ConnectionService connections = new ConnectionService(
                    GameClient::new, GameServer::startHosted, Thread::startVirtualThread, SwingUtilities::invokeLater);
            GamePresenter presenter = new GamePresenter(window, connections);
            window.show(presenter);
        });
    }
}
