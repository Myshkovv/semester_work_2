package org.example.net;

import org.example.application.ClientCommand;
import org.example.application.GameConnection;
import org.example.application.GameHost;
import org.example.application.ServerEvent;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.function.Consumer;

public final class GameClient implements GameConnection {
    public static final int DEFAULT_PORT = TcpConnection.PORT;

    private final Socket socket = new Socket();
    private final BlockingQueue<ClientCommand> outgoing = new ArrayBlockingQueue<>(32);

    public void listen(String host, Consumer<ServerEvent> onEvent) throws IOException {
        listen(host, DEFAULT_PORT, onEvent);
    }

    @Override
    public void listen(String host, int port, Consumer<ServerEvent> onEvent) throws IOException {
        listen(host, port, null, onEvent);
    }

    @Override
    public void listenAsHost(GameHost server, Consumer<ServerEvent> onEvent) throws IOException {
        listen("127.0.0.1", server.port(), server.hostTicket(), onEvent);
    }

    private void listen(String host, int port, String hostTicket, Consumer<ServerEvent> onEvent) throws IOException {
        socket.connect(new InetSocketAddress(host, port), 3000);
        socket.setSoTimeout(5000);

        TcpConnection connection = new TcpConnection(socket);
        connection.send(GameProtocol.encodeHello(hostTicket));

        String firstLine = connection.read();
        if (firstLine == null) {
            throw new IOException("Сервер закрыл соединение при подключении");
        }
        ServerEvent first = decodeEvent(firstLine);
        if (first instanceof ServerEvent.Rejected) {
            onEvent.accept(first);
            return;
        }
        if (!(first instanceof ServerEvent.RoleAssigned)) {
            throw new IOException("Сервер не прислал роль");
        }

        socket.setSoTimeout(0);
        Thread writer = Thread.startVirtualThread(() -> writeMessages(connection));
        try {
            onEvent.accept(first);
            String message;
            while ((message = connection.read()) != null) {
                onEvent.accept(decodeEvent(message));
            }
        } finally {
            writer.interrupt();
        }
    }

    private ServerEvent decodeEvent(String line) throws IOException {
        try {
            return GameProtocol.decodeServerEvent(line);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Сервер прислал некорректный ответ", exception);
        }
    }

    @Override
    public boolean send(ClientCommand command) {
        return outgoing.offer(command);
    }

    private void writeMessages(TcpConnection connection) {
        try (socket) {
            while (true) {
                ClientCommand command = outgoing.take();
                connection.send(GameProtocol.encodeCommand(command));
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (IOException exception) {
            System.err.println("Отправка завершена: " + exception.getMessage());
        }
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }

    public static void main(String[] args) {
        try (GameClient client = new GameClient()) {
            client.listen("127.0.0.1", System.out::println);
        } catch (IOException exception) {
            System.err.println("Ошибка подключения: " + exception.getMessage());
        }
    }
}
