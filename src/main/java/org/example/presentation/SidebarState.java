package org.example.presentation;

import org.example.application.enums.Role;
import org.example.game.GameState;
import org.example.game.enums.FighterType;
import org.example.game.enums.Phase;
import org.example.game.enums.TowerType;
import org.example.game.model.GameSnapshot;

public record SidebarState(Role role, int coins, boolean building, boolean deploying) {
    public static final SidebarState EMPTY = new SidebarState(null, 0, false, false);

    public static SidebarState from(GameSnapshot snapshot, Role role) {
        if (snapshot == null || role == null) {
            return EMPTY;
        }
        return switch (role) {
            case DEFENDER -> new SidebarState(role, snapshot.defenderCoins(), snapshot.phase() == Phase.SETUP, false);
            case ATTACKER -> new SidebarState(role, snapshot.attackerCoins(), false, snapshot.phase() == Phase.BATTLE);
        };
    }

    public boolean canBuy(TowerType type) {
        return building && coins >= type.price();
    }

    public boolean canBuy(FighterType type) {
        return maxGroupSize(type) > 0;
    }

    public int maxGroupSize(FighterType type) {
        if (!deploying || type == null) {
            return 0;
        }
        return Math.min(coins / type.price(), GameState.MAX_DEPLOY_GROUP);
    }
}
