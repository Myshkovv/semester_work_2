package org.example.presentation;

import org.example.application.ClientCommand;
import org.example.application.ConnectionService;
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
import org.example.presentation.GameView.Announcement;
import org.example.presentation.GameView.AnnouncementStyle;
import org.example.presentation.GameView.RoundControls;

import java.io.IOException;

public final class GamePresenter implements ConnectionService.Listener {
    private final GameView view;
    private final ConnectionService connections;
    private GameSnapshot snapshot;
    private Role role;
    private Seat seat;

    public GamePresenter(GameView view, ConnectionService connections) {
        this.view = view;
        this.connections = connections;
    }

    public void connect(String host, int port) {
        if (!connections.isActive()) {
            showConnecting("Подключение…");
            connections.connect(host, port, this);
        }
    }

    public void host(int port, Role chosenRole) {
        if (!connections.isActive()) {
            showConnecting("Запуск сервера…");
            connections.host(port, chosenRole, this);
        }
    }

    private void showConnecting(String status) {
        view.showStatus(status);
        view.setConnectionEnabled(false);
    }

    public void onCellClick(int x, int y, int groupSize, Tower.Type towerType, Fighter.Type fighterType) {
        if (role == null || snapshot == null || snapshot.phase() == Phase.FINISHED) {
            return;
        }
        Cell cell = new Cell(x, y);
        int roundId = snapshot.roundId();
        SidebarState sidebar = SidebarState.from(snapshot, role);
        if (role == Role.DEFENDER) {
            if (!sidebar.building()) {
                view.showNotice("Расстановка зафиксирована до конца раунда");
                return;
            }
            boolean removingTower = snapshot.towers().containsKey(cell);
            if (!removingTower && towerType == null) {
                view.showNotice("Выбери башню в меню слева");
                return;
            }
            ClientCommand command = removingTower
                    ? new ClientCommand.Remove(roundId, cell)
                    : new ClientCommand.Build(roundId, cell, towerType);
            send(command);
            return;
        }

        if (!sidebar.deploying()) {
            view.showNotice("Дождись начала боя");
            return;
        }
        if (fighterType == null) {
            view.showNotice("Выбери бойца в меню слева");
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
        if (!connections.send(command)) {
            view.showNotice("Очередь команд заполнена");
        }
    }

    @Override
    public void onDisconnected(IOException failure) {
        clearConnection(failure == null ? "Сервер закрыл соединение" : failure.getMessage());
    }

    @Override
    public void onEvent(ServerEvent event) {
        switch (event) {
            case ServerEvent.RoleAssigned assigned -> {
                role = assigned.role();
                seat = assigned.seat();
                String roleName = role == Role.DEFENDER ? "защитник" : "атакующий";
                view.showStatus((seat == Seat.HOST ? "Хост — " : "Подключено — ") + roleName);
            }
            case ServerEvent.StateUpdated updated -> updateSnapshot(updated.snapshot());
            case ServerEvent.Rejected rejected -> {
                String description = describeRejection(rejected.reason());
                if (role == null) {
                    connections.close();
                    clearConnection(description);
                } else {
                    view.showNotice(description);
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
        RoundControls controls = new RoundControls(canStart(), canEnd(), canRestart(), canSwapRoles());
        view.showGame(snapshot, controls, SidebarState.from(snapshot, role));
        announcePhase(previous, nextSnapshot);
        if (previous != null && previous.phase() == Phase.FINISHED && snapshot.phase() == Phase.SETUP) {
            view.showNotice(" ");
        }
    }

    private void announcePhase(GameSnapshot previous, GameSnapshot next) {
        if (next.players() < 2) {
            view.showAnnouncement(null);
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
        view.showAnnouncement(announcement);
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
        clearState();
        view.showStatus(status);
        view.setConnectionEnabled(true);
        view.showGame(null, new RoundControls(false, false, false, false), SidebarState.EMPTY);
        view.showAnnouncement(null);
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

    private void clearState() {
        snapshot = null;
        role = null;
        seat = null;
    }

    public void close() {
        view.showAnnouncement(null);
        clearState();
        connections.close();
    }
}
