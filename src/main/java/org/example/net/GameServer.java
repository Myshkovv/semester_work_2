package org.example.net;

import org.example.game.GameSnapshot.Cell;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameState;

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
    private enum Role {
        DEFENDER, ATTACKER
    }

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
    private GameState game = new GameState();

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
                peer.connection().send("REJECT EXPECTED_HELLO");
                return;
            }
            socket.setSoTimeout(0);

            boolean joined = gameLoop.submit(() -> join(peer)).get();
            if (!joined) {
                peer.connection().send("REJECT ROOM_FULL");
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
                peer.send("ROLE " + role);
                broadcastState();
                return true;
            }
        }
        return false;
    }

    private void leave(Peer peer) {
        if (players.values().remove(peer)) {
            if (game.phase() != Phase.SETUP || !players.containsKey(Role.DEFENDER)) {
                game = new GameState(game.roundId() + 1);
            }
            broadcastState();
        }
    }

    private void onCommand(Peer peer, String command) {
        String[] parts = command.split(" ");
        if (parts.length == 0) {
            peer.send("REJECT UNKNOWN_COMMAND");
            return;
        }
        int expectedLength = switch (parts[0]) {
            case "BUILD", "REMOVE" -> 4;
            case "DEPLOY" -> parts.length == 5 ? 5 : 4;
            case "READY", "END_ROUND", "NEW_GAME" -> 2;
            default -> 0;
        };
        if (expectedLength == 0) {
            peer.send("REJECT UNKNOWN_COMMAND");
            return;
        }
        if (parts.length != expectedLength) {
            peer.send("REJECT BAD_COMMAND");
            return;
        }

        try {
            if (Integer.parseInt(parts[1]) != game.roundId()) {
                if (parts[0].equals("NEW_GAME")) {
                    peer.send(encodeCurrentState());
                } else {
                    peer.send("REJECT STALE_ROUND");
                }
                return;
            }

            switch (parts[0]) {
                case "BUILD", "REMOVE" -> applyCellCommand(peer, parts, Role.DEFENDER);
                case "DEPLOY" -> applyCellCommand(peer, parts, Role.ATTACKER);
                case "READY" -> ready(peer);
                case "END_ROUND" -> endRound(peer);
                case "NEW_GAME" -> newGame(peer);
            }
        } catch (NumberFormatException exception) {
            peer.send("REJECT BAD_COMMAND");
        }
    }

    private void applyCellCommand(Peer peer, String[] parts, Role requiredRole) {
        if (players.get(requiredRole) != peer) {
            peer.send("REJECT WRONG_ROLE");
            return;
        }
        Cell cell = new Cell(Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));

        String result = switch (parts[0]) {
            case "BUILD" -> game.build(cell).name();
            case "REMOVE" -> game.removeTower(cell).name();
            case "DEPLOY" -> game.deploy(cell, parts.length == 5 ? Integer.parseInt(parts[4]) : 1).name();
            default -> throw new IllegalArgumentException("Неизвестная команда с координатами");
        };
        if (result.equals("OK")) {
            broadcastState();
        } else {
            peer.send("REJECT " + result);
        }
    }

    private void ready(Peer peer) {
        if (players.get(Role.DEFENDER) != peer) {
            peer.send("REJECT WRONG_ROLE");
        } else if (players.size() != 2) {
            peer.send("REJECT WAITING_FOR_PLAYER");
        } else if (game.startBattle()) {
            broadcastState();
        } else {
            peer.send("REJECT ALREADY_STARTED");
        }
    }

    private void endRound(Peer peer) {
        if (players.get(Role.ATTACKER) != peer) {
            peer.send("REJECT WRONG_ROLE");
        } else if (game.endRound()) {
            broadcastState();
        } else {
            peer.send("REJECT ROUND_NOT_ACTIVE");
        }
    }

    private void newGame(Peer peer) {
        if (game.phase() != Phase.FINISHED) {
            peer.send("REJECT MATCH_NOT_FINISHED");
        } else if (players.size() != 2) {
            peer.send("REJECT WAITING_FOR_PLAYER");
        } else {
            game = new GameState(game.roundId() + 1);
            broadcastState();
        }
    }

    private void tick() {
        if (game.tick()) {
            broadcastState();
        }
    }

    private String encodeCurrentState() {
        return GameProtocol.encodeState(game.snapshot(players.size()));
    }

    private void broadcastState() {
        String state = encodeCurrentState();
        for (Peer peer : players.values()) {
            peer.send(state);
        }
    }
}
