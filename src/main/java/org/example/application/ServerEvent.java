package org.example.application;

import org.example.application.enums.RejectionReason;
import org.example.application.enums.Role;
import org.example.application.enums.Seat;
import org.example.game.model.GameSnapshot;

public sealed interface ServerEvent permits ServerEvent.StateUpdated, ServerEvent.RoleAssigned, ServerEvent.Rejected {
    record StateUpdated(GameSnapshot snapshot) implements ServerEvent {
    }

    record RoleAssigned(Role role, Seat seat) implements ServerEvent {
    }

    record Rejected(RejectionReason reason) implements ServerEvent {
    }
}
