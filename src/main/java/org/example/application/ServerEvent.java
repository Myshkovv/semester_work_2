package org.example.application;

import org.example.application.MatchSession.Role;
import org.example.application.MatchSession.Seat;
import org.example.game.GameSnapshot;

public sealed interface ServerEvent permits ServerEvent.StateUpdated, ServerEvent.RoleAssigned, ServerEvent.Rejected {
    record StateUpdated(GameSnapshot snapshot) implements ServerEvent {
    }

    record RoleAssigned(Role role, Seat seat) implements ServerEvent {
    }

    record Rejected(RejectionReason reason) implements ServerEvent {
    }

    enum RejectionReason {
        ROOM_FULL, EXPECTED_HELLO, UNKNOWN_COMMAND, BAD_COMMAND, WRONG_ROLE, STALE_ROUND,
        WAITING_FOR_PLAYER, ALREADY_STARTED, ROUND_NOT_ACTIVE, MATCH_NOT_FINISHED,
        INVALID_CELL, OCCUPIED, BUILD_ONLY_IN_SETUP, NO_TOWER, TOWER_CONFIRMED, NO_TOWERS,
        BATTLE_NOT_STARTED, INVALID_SPAWN, SPAWN_OCCUPIED, NO_FIGHTERS, NOT_ENOUGH_SPAWNS,
        INVALID_GROUP_SIZE, UNRECOGNIZED
    }
}
