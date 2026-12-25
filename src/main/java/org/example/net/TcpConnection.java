package org.example.net;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

final class TcpConnection {
    static final int PORT = 5050;

    private final BufferedReader reader;
    private final BufferedWriter writer;

    TcpConnection(Socket socket) throws IOException {
        reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)
        );
        writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)
        );
    }

    String read() throws IOException {
        return reader.readLine();
    }

    void send(String message) throws IOException {
        writer.write(message);
        writer.write('\n');
        writer.flush();
    }
}