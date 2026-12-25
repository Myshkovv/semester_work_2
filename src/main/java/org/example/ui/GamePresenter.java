package org.example.ui;

import org.example.application.ClientCommand;
import org.example.application.DeployCommand;
import org.example.application.MatchSession.Role;
import org.example.application.ServerEvent;
import org.example.application.ServerEvent.RejectionReason;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Cell;
import org.example.game.GameSnapshot.Phase;
import org.example.net.GameClient;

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
    private Role role;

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
        if (role == null || snapshot == null || snapshot.phase() == Phase.FINISHED) {
            return;
        }
        Cell cell = new Cell(x, y);
        int roundId = snapshot.roundId();
        if (role == Role.DEFENDER) {
            if (snapshot.phase() != Phase.SETUP) {
                showNotice.accept("Расстановка зафиксирована до конца раунда");
                return;
            }
            ClientCommand command = snapshot.towers().containsKey(cell)
                    ? new ClientCommand.Remove(roundId, cell)
                    : new ClientCommand.Build(roundId, cell);
            send(command);
            return;
        }

        if (snapshot.phase() != Phase.BATTLE) {
            showNotice.accept("Дождись начала боя");
            return;
        }
        send(new DeployCommand(roundId, cell, groupSize));
    }

    public void startBattle() {
        if (canStart()) {
            send(new ClientCommand.Ready(snapshot.roundId()));
        }
    }

    public void endRound() {
        if (canEnd()) {
            send(new ClientCommand.EndRound(snapshot.roundId()));
        }
    }

    public void newGame() {
        if (canRestart()) {
            send(new ClientCommand.NewGame(snapshot.roundId()));
        }
    }

    private void send(ClientCommand command) {
        if (!activeClient.send(command)) {
            showNotice.accept("Очередь команд заполнена");
        }
    }

    private void listenInBackground(GameClient client) {
        String endStatus;
        try (client) {
            client.listen("127.0.0.1", event -> SwingUtilities.invokeLater(() -> {
                if (activeClient == client) {
                    applyEvent(event);
                }
            }));
            endStatus = "Сервер закрыл соединение";
        } catch (IOException exception) {
            endStatus = exception.getMessage();
        }

        String status = endStatus;
        SwingUtilities.invokeLater(() -> {
            if (activeClient == client) {
                clearConnection(status);
            }
        });
    }

    private void applyEvent(ServerEvent event) {
        switch (event) {
            case ServerEvent.RoleAssigned assigned -> {
                role = assigned.role();
                showStatus.accept(role == Role.DEFENDER
                        ? "Подключено — защитник"
                        : "Подключено — атакующий");
            }
            case ServerEvent.StateUpdated updated -> updateSnapshot(updated.snapshot());
            case ServerEvent.Rejected rejected -> {
                String description = describeRejection(rejected.reason());
                if (role == null) {
                    clearConnection(description);
                } else {
                    showNotice.accept(description);
                }
            }
        }
    }

    private String describeRejection(RejectionReason reason) {
        return switch (reason) {
            case ROOM_FULL -> "В матче уже два игрока";
            case EXPECTED_HELLO -> "Сервер отклонил подключение";
            case UNKNOWN_COMMAND, BAD_COMMAND -> "Сервер отклонил формат команды";
            case WRONG_ROLE -> "Твоей роли недоступно это действие";
            case INVALID_CELL -> "Эта клетка недоступна для строительства";
            case OCCUPIED -> "На этой клетке уже есть башня";
            case BUILD_ONLY_IN_SETUP -> "Расстановка зафиксирована до конца раунда";
            case NO_TOWER -> "На этой клетке нет башни";
            case TOWER_CONFIRMED -> "Подтверждённую башню нельзя вернуть в запас";
            case NO_TOWERS -> "Запас башен на эту фазу закончился";
            case PATH_BLOCKED -> "Башня перекроет путь к базе";
            case WAITING_FOR_PLAYER -> "Дождись второго игрока";
            case BATTLE_NOT_STARTED, ROUND_NOT_ACTIVE -> "Дождись начала боя";
            case ALREADY_STARTED -> "Бой уже начался";
            case STALE_ROUND -> "Раунд уже сменился";
            case MATCH_NOT_FINISHED -> "Новая игра доступна после завершения матча";
            case INVALID_SPAWN -> "Выбери голубую точку высадки на краю поля";
            case SPAWN_OCCUPIED -> "Точка высадки занята бойцом";
            case NO_FIGHTERS -> "В запасе недостаточно бойцов";
            case NOT_ENOUGH_SPAWNS -> "Недостаточно свободных точек высадки";
            case INVALID_GROUP_SIZE -> "Недопустимый размер группы";
            case UNRECOGNIZED -> "Сервер отклонил действие";
        };
    }

    private void updateSnapshot(GameSnapshot nextSnapshot) {
        boolean wasFinished = snapshot != null && snapshot.phase() == Phase.FINISHED;
        snapshot = nextSnapshot;
        showGame.accept(snapshot, new RoundControls(canStart(), canEnd(), canRestart()));
        if (wasFinished && snapshot.phase() == Phase.SETUP) {
            showNotice.accept("Нажми на клетку");
        }
    }

    private void clearConnection(String status) {
        activeClient = null;
        snapshot = null;
        role = null;
        showStatus.accept(status);
        setConnectEnabled.accept(true);
        showGame.accept(null, new RoundControls(false, false, false));
    }

    private boolean canStart() {
        return role == Role.DEFENDER && snapshot != null
                && snapshot.phase() == Phase.SETUP && snapshot.players() == 2;
    }

    private boolean canEnd() {
        return role == Role.ATTACKER && snapshot != null && snapshot.phase() == Phase.BATTLE;
    }

    private boolean canRestart() {
        return snapshot != null && snapshot.phase() == Phase.FINISHED && snapshot.players() == 2;
    }

    public void close() {
        GameClient client = activeClient;
        activeClient = null;
        snapshot = null;
        role = null;
        if (client != null) {
            try {
                client.close();
            } catch (IOException exception) {
                System.err.println("Не удалось закрыть соединение: " + exception.getMessage());
            }
        }
    }
}
