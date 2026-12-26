package org.example.application;

import java.io.IOException;
import java.util.function.Consumer;

public interface GameConnection extends AutoCloseable {
    void listen(String host, int port, Consumer<ServerEvent> onEvent) throws IOException;

    void listenAsHost(GameHost server, Consumer<ServerEvent> onEvent) throws IOException;

    boolean send(ClientCommand command);

    @Override
    void close() throws IOException;
}
