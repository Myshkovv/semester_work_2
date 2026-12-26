package org.example.application;

import org.example.application.MatchSession.Role;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ConnectionService implements AutoCloseable {
    public interface Listener {
        void onEvent(ServerEvent event);

        void onDisconnected(IOException failure);
    }

    @FunctionalInterface
    private interface ConnectionTask {
        void run(GameConnection connection, Consumer<ServerEvent> onEvent) throws IOException;
    }

    private final Supplier<GameConnection> clientFactory;
    private final GameHost.Factory hostFactory;
    private final Executor network;
    private final Executor events;
    private GameConnection active;

    // Вызовы сервиса и обработка событий выполняются в одном потоке.
    public ConnectionService(Supplier<GameConnection> clientFactory, GameHost.Factory hostFactory,
                             Executor network, Executor events) {
        this.clientFactory = clientFactory;
        this.hostFactory = hostFactory;
        this.network = network;
        this.events = events;
    }

    public boolean isActive() {
        return active != null;
    }

    public void connect(String host, int port, Listener listener) {
        begin(listener, (connection, onEvent) -> connection.listen(host, port, onEvent));
    }

    public void host(int port, Role role, Listener listener) {
        begin(listener, (connection, onEvent) -> {
            try (GameHost server = hostFactory.start(port, role)) {
                connection.listenAsHost(server, onEvent);
            }
        });
    }

    private void begin(Listener listener, ConnectionTask task) {
        if (isActive()) {
            return;
        }
        GameConnection connection = clientFactory.get();
        active = connection;
        network.execute(() -> listen(connection, listener, task));
    }

    private void listen(GameConnection connection, Listener listener, ConnectionTask task) {
        try (connection) {
            task.run(connection, event -> events.execute(() -> {
                if (active == connection) {
                    listener.onEvent(event);
                }
            }));
        } catch (IOException exception) {
            disconnected(connection, listener, exception);
            return;
        }
        disconnected(connection, listener, null);
    }

    private void disconnected(GameConnection connection, Listener listener, IOException failure) {
        events.execute(() -> {
            if (active == connection) {
                active = null;
                listener.onDisconnected(failure);
            }
        });
    }

    public boolean send(ClientCommand command) {
        return active != null && active.send(command);
    }

    @Override
    public void close() {
        GameConnection connection = active;
        active = null;
        if (connection != null) {
            try {
                connection.close();
            } catch (IOException exception) {
                System.err.println("Не удалось закрыть соединение: " + exception.getMessage());
            }
        }
    }
}
