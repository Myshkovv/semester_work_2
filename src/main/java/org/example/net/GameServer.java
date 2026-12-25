package org.example.net;

import org.example.application.ClientCommand;
import org.example.application.MatchSession;
import org.example.application.MatchSession.CommandResult;
import org.example.application.MatchSession.Role;
import org.example.net.GameProtocol.CommandFormatException;
import org.example.game.GameSnapshot.Phase;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.EnumMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class GameServer {
    private static final long TICK_MILLIS = 500;

    private record Peer(Socket socket, TcpConnection connection, BlockingQueue<String> outgoing) {
        Peer(Socket socket) throws IOException {
            this(socket, new TcpConnection(socket), new ArrayBlockingQueue<>(32));
        }

        void send(String message) {
            if (!outgoing.offer(message)) {
                try {
                    socket.close();
                } catch (IOException exception) {
                    System.err.println("Ошибка закрытия сокета: " + exception.getMessage());
                }
            }
        }

        void writeMessages() {
            try (socket) {
                while (true) {
                    connection.send(outgoing.take());
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } catch (IOException exception) {
                System.err.println("Отправка завершена: " + exception.getMessage());
            }
        }
    }

    private final ScheduledExecutorService gameLoop = Executors.newSingleThreadScheduledExecutor();
    private final EnumMap<Role, Peer> players = new EnumMap<>(Role.class);
    private final MatchSession session = new MatchSession();

    public static void main(String[] args) throws IOException {
        new GameServer().serve();
    }

    private void serve() throws IOException {
        try (gameLoop; ServerSocket listener = new ServerSocket()) {
            listener.bind(new InetSocketAddress("127.0.0.1", TcpConnection.PORT));
            gameLoop.scheduleAtFixedRate(this::tick, TICK_MILLIS, TICK_MILLIS, TimeUnit.MILLISECONDS);
            System.out.println("Сервер слушает 127.0.0.1:" + TcpConnection.PORT);
            while (true) {
                Socket socket = listener.accept();
                Thread.startVirtualThread(() -> handle(socket));
            }
        }
    }

    private void handle(Socket socket) {
        try (socket) {
            socket.setSoTimeout(5000);
            Peer peer = new Peer(socket);
            String hello = peer.connection().read();
            if (hello == null) {
                return;
            }
            if (!hello.equals("HELLO 1")) {
                peer.connection().send(GameProtocol.encodeRejection("EXPECTED_HELLO"));
                return;
            }
            socket.setSoTimeout(0);

            boolean joined = gameLoop.submit(() -> join(peer)).get();
            if (!joined) {
                peer.connection().send(GameProtocol.encodeRejection("ROOM_FULL"));
                return;
            }

            Thread writer = Thread.startVirtualThread(peer::writeMessages);
            try {
                String line;
                while ((line = peer.connection().read()) != null) {
                    String command = line;
                    gameLoop.submit(() -> onCommand(peer, command)).get();
                }
            } finally {
                writer.interrupt();
                gameLoop.execute(() -> leave(peer));
            }
        } catch (IOException exception) {
            System.err.println("Соединение завершено: " + exception.getMessage());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException exception) {
            System.err.println("Ошибка матча: " + exception.getCause());
        }
    }

    private boolean join(Peer peer) {
        for (Role role : Role.values()) {
            if (!players.containsKey(role)) {
                players.put(role, peer);
                peer.send(GameProtocol.encodeRole(role));
                broadcastState();
                return true;
            }
        }
        return false;
    }

    private void leave(Peer peer) {
        if (players.values().remove(peer)) {
            if (session.phase() != Phase.SETUP || !players.containsKey(Role.DEFENDER)) {
                session.reset();
            }
            broadcastState();
        }
    }

    private void onCommand(Peer peer, String line) {
        ClientCommand command;
        try {
            command = GameProtocol.decodeCommand(line);
        } catch (CommandFormatException exception) {
            peer.send(GameProtocol.encodeRejection(exception.getMessage()));
            return;
        }

        CommandResult result = session.apply(roleOf(peer), players.size(), command);
        switch (result.outcome()) {
            case APPLIED -> broadcastState();
            case NO_CHANGE -> peer.send(encodeCurrentState());
            case REJECTED -> peer.send(GameProtocol.encodeRejection(result.reason()));
        }
    }

    private Role roleOf(Peer peer) {
        for (var entry : players.entrySet()) {
            if (entry.getValue() == peer) {
                return entry.getKey();
            }
        }
        return null;
    }

    private void tick() {
        if (session.tick()) {
            broadcastState();
        }
    }

    private String encodeCurrentState() {
        return GameProtocol.encodeState(session.snapshot(players.size()));
    }

    private void broadcastState() {
        String state = encodeCurrentState();
        for (Peer peer : players.values()) {
            peer.send(state);
        }
    }
}
