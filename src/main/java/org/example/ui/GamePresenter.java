package org.example.ui;

import org.example.application.ClientCommand;
import org.example.application.DeployCommand;
import org.example.application.MatchSession.Role;
import org.example.application.MatchSession.Seat;
import org.example.application.ServerEvent;
import org.example.application.ServerEvent.RejectionReason;
import org.example.game.Fighter;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Cell;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameSnapshot.Winner;
import org.example.game.Tower;
import org.example.net.GameClient;
import org.example.net.GameServer;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class GamePresenter {
    public record RoundControls(Role role, boolean canStart, boolean canEnd, boolean canRestart, boolean canSwapRoles) {
    }

    enum AnnouncementStyle {
        ROUND, ATTACK, VICTORY, DEFEAT
    }

    record Announcement(String text, AnnouncementStyle style) {
    }

    @FunctionalInterface
    private interface ConnectionTask {
        void run(GameClient client, Consumer<ServerEvent> onEvent) throws IOException;
    }

    private final Consumer<String> showStatus;
    private final Consumer<Boolean> setConnectEnabled;
    private final Consumer<String> showNotice;
    private final BiConsumer<GameSnapshot, RoundControls> showGame;
    private final Consumer<Announcement> showAnnouncement;

    private GameClient activeClient;
    private GameSnapshot snapshot;
    private Role role;
    private Seat seat;

    public GamePresenter(Consumer<String> showStatus, Consumer<Boolean> setConnectEnabled,
                         Consumer<String> showNotice, BiConsumer<GameSnapshot, RoundControls> showGame,
                         Consumer<Announcement> showAnnouncement) {
        this.showStatus = showStatus;
        this.setConnectEnabled = setConnectEnabled;
        this.showNotice = showNotice;
        this.showGame = showGame;
        this.showAnnouncement = showAnnouncement;
    }

    public void connect(String host, int port) {
        beginConnection("Подключение…", (client, onEvent) -> client.listen(host, port, onEvent));
    }

    public void host(int port, Role chosenRole) {
        beginConnection("Запуск сервера…", (client, onEvent) -> {
            try (GameServer server = GameServer.startHosted(port, chosenRole)) {
                client.listenAsHost(server, onEvent);
            }
        });
    }

    private void beginConnection(String status, ConnectionTask task) {
        if (activeClient != null) {
            return;
        }

        GameClient client = new GameClient();
        activeClient = client;
        showStatus.accept(status);
        setConnectEnabled.accept(false);
        Thread.startVirtualThread(() -> listenInBackground(client, task));
    }

    public void onCellClick(int x, int y, int groupSize, Tower.Type towerType, Fighter.Type fighterType) {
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
            boolean removingTower = snapshot.towers().containsKey(cell);
            if (!removingTower && towerType == null) {
                showNotice.accept("Выбери башню в меню слева");
                return;
            }
            ClientCommand command = removingTower
                    ? new ClientCommand.Remove(roundId, cell)
                    : new ClientCommand.Build(roundId, cell, towerType);
            send(command);
            return;
        }

        if (snapshot.phase() != Phase.BATTLE) {
            showNotice.accept("Дождись начала боя");
            return;
        }
        if (fighterType == null) {
            showNotice.accept("Выбери бойца в меню слева");
            return;
        }
        send(new DeployCommand(roundId, cell, groupSize, fighterType));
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

    public void swapRolesAndStart() {
        if (canSwapRoles()) {
            send(new ClientCommand.NewGame(snapshot.roundId(), true));
        }
    }

    private void send(ClientCommand command) {
        if (!activeClient.send(command)) {
            showNotice.accept("Очередь команд заполнена");
        }
    }

    private void listenInBackground(GameClient client, ConnectionTask task) {
        String endStatus;
        try (client) {
            task.run(client, event -> SwingUtilities.invokeLater(() -> {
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
                seat = assigned.seat();
                String roleName = role == Role.DEFENDER ? "защитник" : "атакующий";
                showStatus.accept((seat == Seat.HOST ? "Хост — " : "Подключено — ") + roleName);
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
            case EXPECTED_HELLO -> "Сервер отклонил подключение. Проверь версию игры";
            case UNKNOWN_COMMAND, BAD_COMMAND -> "Сервер отклонил формат команды";
            case WRONG_ROLE -> "Твоей роли недоступно это действие";
            case INVALID_CELL -> "Эта клетка недоступна для строительства";
            case OCCUPIED -> "На этой клетке уже есть башня";
            case BUILD_ONLY_IN_SETUP -> "Расстановка зафиксирована до конца раунда";
            case NO_TOWER -> "На этой клетке нет башни";
            case TOWER_CONFIRMED -> "Подтверждённую башню нельзя вернуть в запас";
            case NO_TOWERS -> "Не хватает монет на башню";
            case WAITING_FOR_PLAYER -> "Дождись второго игрока";
            case BATTLE_NOT_STARTED, ROUND_NOT_ACTIVE -> "Дождись начала боя";
            case ALREADY_STARTED -> "Бой уже начался";
            case STALE_ROUND -> "Раунд уже сменился";
            case MATCH_NOT_FINISHED -> "Новая игра доступна после завершения матча";
            case INVALID_SPAWN -> "Выбери голубую точку высадки на краю поля";
            case SPAWN_OCCUPIED -> "Точка высадки занята бойцом";
            case NO_FIGHTERS -> "Не хватает монет на выбранную группу";
            case NOT_ENOUGH_SPAWNS -> "Недостаточно свободных точек высадки";
            case INVALID_GROUP_SIZE -> "Недопустимый размер группы";
            case UNRECOGNIZED -> "Сервер отклонил действие";
        };
    }

    private void updateSnapshot(GameSnapshot nextSnapshot) {
        GameSnapshot previous = snapshot;
        snapshot = nextSnapshot;
        showGame.accept(snapshot, new RoundControls(role, canStart(), canEnd(), canRestart(), canSwapRoles()));
        announcePhase(previous, nextSnapshot);
        if (previous != null && previous.phase() == Phase.FINISHED && snapshot.phase() == Phase.SETUP) {
            showNotice.accept(" ");
        }
    }

    private void announcePhase(GameSnapshot previous, GameSnapshot next) {
        if (next.players() < 2) {
            showAnnouncement.accept(null);
            return;
        }
        if (previous != null && previous.players() == 2 && previous.roundId() == next.roundId()
                && previous.phase() == next.phase()) {
            return;
        }

        Announcement announcement = switch (next.phase()) {
            case SETUP -> new Announcement("РАУНД " + next.round(), AnnouncementStyle.ROUND);
            case ATTACK_INTRO -> new Announcement("АТАКА", AnnouncementStyle.ATTACK);
            case BATTLE -> null;
            case FINISHED -> resultAnnouncement(next.winner());
        };
        showAnnouncement.accept(announcement);
    }

    private Announcement resultAnnouncement(Winner winner) {
        if (role == null || winner == null) {
            return null;
        }
        boolean won = switch (role) {
            case ATTACKER -> winner == Winner.ATTACKER;
            case DEFENDER -> winner == Winner.DEFENDER;
        };
        return won ? new Announcement("ПОБЕДА", AnnouncementStyle.VICTORY)
                : new Announcement("ПОРАЖЕНИЕ", AnnouncementStyle.DEFEAT);
    }

    private void clearConnection(String status) {
        activeClient = null;
        snapshot = null;
        role = null;
        seat = null;
        showStatus.accept(status);
        setConnectEnabled.accept(true);
        showGame.accept(null, new RoundControls(null, false, false, false, false));
        showAnnouncement.accept(null);
    }

    private boolean canStart() {
        return role == Role.DEFENDER && snapshot != null
                && snapshot.phase() == Phase.SETUP && snapshot.players() == 2;
    }

    private boolean canEnd() {
        return role == Role.ATTACKER && snapshot != null && snapshot.phase() == Phase.BATTLE;
    }

    private boolean canRestart() {
        return seat != null && seat != Seat.GUEST && snapshot != null
                && snapshot.phase() == Phase.FINISHED && snapshot.players() == 2;
    }

    private boolean canSwapRoles() {
        return seat == Seat.HOST && canRestart();
    }

    public void close() {
        showAnnouncement.accept(null);
        GameClient client = activeClient;
        activeClient = null;
        snapshot = null;
        role = null;
        seat = null;
        if (client != null) {
            try {
                client.close();
            } catch (IOException exception) {
                System.err.println("Не удалось закрыть соединение: " + exception.getMessage());
            }
        }
    }
}
