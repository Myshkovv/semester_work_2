package org.example.application;

import org.example.application.enums.Role;

import java.io.IOException;

public interface GameHost extends AutoCloseable {
    @FunctionalInterface
    interface Factory {
        GameHost start(int port, Role role) throws IOException;
    }

    int port();

    String hostTicket();

    @Override
    void close();
}
