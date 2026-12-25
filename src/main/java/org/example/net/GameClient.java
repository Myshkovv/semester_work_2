package org.example.net;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.function.Consumer;

public final class GameClient implements AutoCloseable {
    private final Socket socket = new Socket();
    private final BlockingQueue<String> outgoing = new ArrayBlockingQueue<>(32);

    public void listen(String host, Consumer<String> onMessage) throws IOException {
        socket.connect(new InetSocketAddress(host, TcpConnection.PORT), 3000);
        socket.setSoTimeout(5000);

        TcpConnection connection = new TcpConnection(socket);
        connection.send("HELLO 1");

        String role = connection.read();
        if ("REJECT ROOM_FULL".equals(role)) {
            throw new IOException("В матче уже два игрока");
        }
        if (!"ROLE DEFENDER".equals(role) && !"ROLE ATTACKER".equals(role)) {
            throw new IOException("Сервер не прислал корректную роль");
        }

        socket.setSoTimeout(0);
        Thread writer = Thread.startVirtualThread(() -> writeMessages(connection));
        try {
            onMessage.accept(role);
            String message;
            while ((message = connection.read()) != null) {
                onMessage.accept(message);
            }
        } finally {
            writer.interrupt();
        }
    }

    public boolean send(String message) {
        return outgoing.offer(message);
    }

    private void writeMessages(TcpConnection connection) {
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
