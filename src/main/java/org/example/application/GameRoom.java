package org.example.application;

import org.example.application.MatchSession.CommandResult;
import org.example.application.MatchSession.Role;
import org.example.application.MatchSession.Seat;
import org.example.game.GameSnapshot.Phase;

import java.util.EnumMap;

/** Все операции комнаты выполняются в одном потоке игрового цикла. */
public final class GameRoom {
    @FunctionalInterface
    public interface Player {
        void send(ServerEvent event);
    }

    private final EnumMap<Role, Player> players = new EnumMap<>(Role.class);
    private final MatchSession session = new MatchSession();
    private Role hostRole;

    public GameRoom(Role hostRole) {
        this.hostRole = hostRole;
    }

    public boolean join(Player player, boolean host) {
        Role role = hostRole == null ? firstFreeRole() : (host ? hostRole : opposite(hostRole));
        if (role == null || players.containsKey(role)) {
            return false;
        }
        players.put(role, player);
        announceRole(role);
        broadcastState();
        return true;
    }

    public void leave(Player player) {
        Role role = roleOf(player);
        if (role == null) {
            return;
        }
        players.remove(role);
        if (session.phase() != Phase.SETUP || !players.containsKey(Role.DEFENDER)) {
            session.reset();
        }
        broadcastState();
    }

    public void apply(Player player, ClientCommand command) {
        Role role = roleOf(player);
        CommandResult result = session.apply(role, seatOf(role), players.size(), command);
        switch (result.outcome()) {
            case APPLIED -> broadcastState();
            case ROLES_SWAPPED -> {
                swapRoles();
                broadcastState();
            }
            case NO_CHANGE -> player.send(currentState());
            case REJECTED -> player.send(new ServerEvent.Rejected(result.reason()));
        }
    }

    public void tick() {
        if (session.tick()) {
            broadcastState();
        }
    }

    private Role firstFreeRole() {
        for (Role role : Role.values()) {
            if (!players.containsKey(role)) {
                return role;
            }
        }
        return null;
    }

    private Role roleOf(Player player) {
        for (var entry : players.entrySet()) {
            if (entry.getValue() == player) {
                return entry.getKey();
            }
        }
        return null;
    }

    private Seat seatOf(Role role) {
        if (hostRole == null) {
            return Seat.STANDALONE;
        }
        return role == hostRole ? Seat.HOST : Seat.GUEST;
    }

    private void swapRoles() {
        Player defender = players.get(Role.DEFENDER);
        Player attacker = players.get(Role.ATTACKER);
        players.put(Role.DEFENDER, attacker);
        players.put(Role.ATTACKER, defender);
        hostRole = opposite(hostRole);
        announceRole(Role.DEFENDER);
        announceRole(Role.ATTACKER);
    }

    private static Role opposite(Role role) {
        return role == Role.DEFENDER ? Role.ATTACKER : Role.DEFENDER;
    }

    private void announceRole(Role role) {
        players.get(role).send(new ServerEvent.RoleAssigned(role, seatOf(role)));
    }

    private ServerEvent.StateUpdated currentState() {
        return new ServerEvent.StateUpdated(session.snapshot(players.size()));
    }

    private void broadcastState() {
        ServerEvent.StateUpdated state = currentState();
        for (Player player : players.values()) {
            player.send(state);
        }
    }
}
