package org.example.net;

import org.example.application.GameHost;
import org.example.application.GameRoom;
import org.example.application.MatchSession.Role;
import org.example.application.ServerEvent;
import org.example.application.ServerEvent.RejectionReason;
import org.example.net.GameProtocol.CommandFormatException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class GameServer implements GameHost {
    private static final long TICK_MILLIS = 500;

    private record Peer(Socket socket, TcpConnection connection, BlockingQueue<String> outgoing)
            implements GameRoom.Player {
        Peer(Socket socket) throws IOException {
            this(socket, new TcpConnection(socket), new ArrayBlockingQueue<>(32));
        }

        @Override
        public void send(ServerEvent event) {
            if (!outgoing.offer(GameProtocol.encodeServerEvent(event))) {
                closeSocket(socket);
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

    private final ServerSocket listener;
    private final String hostTicket;
    private final Thread acceptThread;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Set<Socket> connections = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService gameLoop = Executors.newSingleThreadScheduledExecutor();
    private final GameRoom room;

    private GameServer(ServerSocket listener, Role hostRole) {
        this.listener = listener;
        room = new GameRoom(hostRole);
        hostTicket = hostRole == null ? null : UUID.randomUUID().toString();
        gameLoop.scheduleAtFixedRate(room::tick, TICK_MILLIS, TICK_MILLIS, TimeUnit.MILLISECONDS);
        acceptThread = Thread.startVirtualThread(this::acceptConnections);
    }

    public static GameServer startHosted(int port, Role role) throws IOException {
        return open(new InetSocketAddress(port), Objects.requireNonNull(role));
    }

    private static GameServer open(InetSocketAddress address, Role hostRole) throws IOException {
        ServerSocket listener = new ServerSocket();
        try {
            listener.setReuseAddress(true);
            listener.bind(address);
            return new GameServer(listener, hostRole);
        } catch (IOException | RuntimeException exception) {
            try {
                listener.close();
            } catch (IOException closeError) {
                exception.addSuppressed(closeError);
            }
            throw exception;
        }
    }

    @Override
    public int port() {
        return listener.getLocalPort();
    }

    @Override
    public String hostTicket() {
        return hostTicket;
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        try (GameServer server = open(new InetSocketAddress("127.0.0.1", TcpConnection.PORT), null)) {
            System.out.println("Сервер слушает 127.0.0.1:" + server.port());
            server.acceptThread.join();
        }
    }

    private void acceptConnections() {
        try {
            while (!closed.get()) {
                Socket socket = listener.accept();
                connections.add(socket);
                if (closed.get()) {
                    connections.remove(socket);
                    closeSocket(socket);
                    break;
                }
                Thread.startVirtualThread(() -> handle(socket));
            }
        } catch (IOException exception) {
            if (!closed.get()) {
                System.err.println("Приём подключений завершён: " + exception.getMessage());
            }
        } finally {
            close();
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
            boolean host = hostTicket != null && socket.getInetAddress().isLoopbackAddress()
                    && GameProtocol.encodeHello(hostTicket).equals(hello);
            if (!host && !GameProtocol.encodeHello(null).equals(hello)) {
                peer.connection().send(GameProtocol.encodeRejection(RejectionReason.EXPECTED_HELLO));
                return;
            }
            socket.setSoTimeout(0);

            boolean joined = gameLoop.submit(() -> room.join(peer, host)).get();
            if (!joined) {
                peer.connection().send(GameProtocol.encodeRejection(RejectionReason.ROOM_FULL));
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
                gameLoop.execute(() -> room.leave(peer));
            }
        } catch (IOException exception) {
            if (!closed.get()) {
                System.err.println("Соединение завершено: " + exception.getMessage());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException exception) {
            System.err.println("Ошибка матча: " + exception.getCause());
        } catch (RejectedExecutionException exception) {
            if (!closed.get()) {
                throw exception;
            }
        } finally {
            connections.remove(socket);
        }
    }

    private void onCommand(Peer peer, String line) {
        try {
            room.apply(peer, GameProtocol.decodeCommand(line));
        } catch (CommandFormatException exception) {
            peer.send(new ServerEvent.Rejected(exception.reason()));
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            listener.close();
        } catch (IOException exception) {
            System.err.println("Не удалось закрыть сервер: " + exception.getMessage());
        }
        for (Socket socket : connections) {
            closeSocket(socket);
        }
        gameLoop.shutdown();
    }

    private static void closeSocket(Socket socket) {
        try {
            socket.close();
        } catch (IOException exception) {
            System.err.println("Не удалось закрыть сокет: " + exception.getMessage());
        }
    }
}
