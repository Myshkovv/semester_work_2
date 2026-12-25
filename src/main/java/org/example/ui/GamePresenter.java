package org.example.ui;

import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Cell;
import org.example.game.GameSnapshot.Phase;
import org.example.net.GameClient;
import org.example.net.GameProtocol;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class GamePresenter {
    public record RoundControls(boolean canStart, boolean canEnd, boolean canRestart) {
    }

    private final Consumer<String> showStatus;
    private final Consumer<Boolean> setConnectEnabled;
    private final Consumer<String> showNotice;
    private final BiConsumer<GameSnapshot, RoundControls> showGame;

    private GameClient activeClient;
    private GameSnapshot snapshot;
    private boolean defender;

    public GamePresenter(Consumer<String> showStatus, Consumer<Boolean> setConnectEnabled,
                         Consumer<String> showNotice, BiConsumer<GameSnapshot, RoundControls> showGame) {
        this.showStatus = showStatus;
        this.setConnectEnabled = setConnectEnabled;
        this.showNotice = showNotice;
        this.showGame = showGame;
    }

    public void connect() {
        if (activeClient != null) {
            return;
        }

        GameClient client = new GameClient();
        activeClient = client;
        showStatus.accept("Подключение к серверу…");
        setConnectEnabled.accept(false);
        Thread.startVirtualThread(() -> listenInBackground(client));
    }

    public void onCellClick(int x, int y, int groupSize) {
        if (snapshot == null || snapshot.phase() == Phase.FINISHED) {
            return;
        }
        String command;
        if (defender) {
            if (snapshot.phase() != Phase.SETUP) {
                showNotice.accept("Расстановка зафиксирована до конца раунда");
                return;
            }
            command = snapshot.towers().containsKey(new Cell(x, y)) ? "REMOVE" : "BUILD";
        } else {
            if (snapshot.phase() != Phase.BATTLE) {
                showNotice.accept("Дождись начала боя");
                return;
            }
            command = "DEPLOY";
        }
        String request = command + " " + snapshot.roundId() + " " + x + " " + y;
        send(defender ? request : request + " " + groupSize);
    }

    public void startBattle() {
        if (canStart()) {
            send("READY " + snapshot.roundId());
        }
    }

    public void endRound() {
        if (canEnd()) {
            send("END_ROUND " + snapshot.roundId());
        }
    }

    public void newGame() {
        if (canRestart()) {
            send("NEW_GAME " + snapshot.roundId());
        }
    }

    private void send(String command) {
        if (!activeClient.send(command)) {
            showNotice.accept("Очередь команд заполнена");
        }
    }

    private void listenInBackground(GameClient client) {
        String endStatus;
        try (client) {
            client.listen("127.0.0.1", message -> SwingUtilities.invokeLater(() -> {
                if (activeClient == client) {
                    applyMessage(message);
                }
            }));
            endStatus = "Сервер закрыл соединение";
        } catch (IOException exception) {
            endStatus = exception.getMessage();
        }

        String status = endStatus;
        SwingUtilities.invokeLater(() -> {
            if (activeClient == client) {
                activeClient = null;
                snapshot = null;
                defender = false;
                showStatus.accept(status);
                setConnectEnabled.accept(true);
                showGame.accept(null, new RoundControls(false, false, false));
            }
        });
    }

    private void applyMessage(String message) {
        switch (message) {
            case "ROLE DEFENDER" -> {
                defender = true;
                showStatus.accept("Подключено — защитник");
            }
            case "ROLE ATTACKER" -> showStatus.accept("Подключено — атакующий");
            case "REJECT INVALID_CELL" -> showNotice.accept("Эта клетка недоступна для строительства");
            case "REJECT OCCUPIED" -> showNotice.accept("На этой клетке уже есть башня");
            case "REJECT BUILD_ONLY_IN_SETUP" -> showNotice.accept("Расстановка зафиксирована до конца раунда");
            case "REJECT NO_TOWER" -> showNotice.accept("На этой клетке нет башни");
            case "REJECT TOWER_CONFIRMED" -> showNotice.accept("Подтверждённую башню нельзя вернуть в запас");
            case "REJECT NO_TOWERS" -> showNotice.accept("Запас башен на эту фазу закончился");
            case "REJECT PATH_BLOCKED" -> showNotice.accept("Башня перекроет путь к базе");
            case "REJECT WAITING_FOR_PLAYER" -> showNotice.accept("Дождись второго игрока");
            case "REJECT BATTLE_NOT_STARTED", "REJECT ROUND_NOT_ACTIVE" ->
                    showNotice.accept("Дождись начала боя");
            case "REJECT STALE_ROUND" -> showNotice.accept("Раунд уже сменился");
            case "REJECT MATCH_NOT_FINISHED" -> showNotice.accept("Новая игра доступна после завершения матча");
            case "REJECT INVALID_SPAWN" -> showNotice.accept("Выбери голубую точку высадки на краю поля");
            case "REJECT SPAWN_OCCUPIED" -> showNotice.accept("Точка высадки занята бойцом");
            case "REJECT NO_FIGHTERS" -> showNotice.accept("В запасе недостаточно бойцов");
            case "REJECT NOT_ENOUGH_SPAWNS" -> showNotice.accept("Недостаточно свободных точек высадки");
            case "REJECT INVALID_GROUP_SIZE" -> showNotice.accept("Недопустимый размер группы");
            default -> {
                if (message.startsWith("STATE ")) {
                    updateSnapshot(message);
                } else {
                    showNotice.accept(message);
                }
            }
        }
    }

    private void updateSnapshot(String message) {
        boolean wasFinished = snapshot != null && snapshot.phase() == Phase.FINISHED;
        try {
            snapshot = GameProtocol.decodeState(message);
        } catch (IllegalArgumentException exception) {
            showNotice.accept("Сервер прислал некорректное состояние");
            return;
        }
        showGame.accept(snapshot, new RoundControls(canStart(), canEnd(), canRestart()));
        if (wasFinished && snapshot.phase() == Phase.SETUP) {
            showNotice.accept("Нажми на клетку");
        }
    }

    private boolean canStart() {
        return defender && snapshot != null
                && snapshot.phase() == Phase.SETUP && snapshot.players() == 2;
    }

    private boolean canEnd() {
        return !defender && snapshot != null && snapshot.phase() == Phase.BATTLE;
    }

    private boolean canRestart() {
        return snapshot != null && snapshot.phase() == Phase.FINISHED && snapshot.players() == 2;
    }

    public void close() {
        GameClient client = activeClient;
        activeClient = null;
        snapshot = null;
        defender = false;
        if (client != null) {
            try {
                client.close();
            } catch (IOException exception) {
                System.err.println("Не удалось закрыть соединение: " + exception.getMessage());
            }
        }
    }
}
