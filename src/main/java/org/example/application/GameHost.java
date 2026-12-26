package org.example.application;

import org.example.application.MatchSession.Role;

import java.io.IOException;

/** Локальный сервер, запущенный на время игры хоста. */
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
