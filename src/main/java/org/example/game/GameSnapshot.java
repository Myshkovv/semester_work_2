package org.example.game;

import java.util.List;
import java.util.Map;

public record GameSnapshot(Phase phase, int roundId, int round, int players, int defenderCoins, int attackerCoins,
                           int baseHp, int secondsLeft, Winner winner, List<Fighter> fighters, Map<Cell, Tower> towers) {
    public enum Phase {
        SETUP, ATTACK_INTRO, BATTLE, FINISHED
    }

    public enum Winner {
        ATTACKER, DEFENDER
    }

    public record Cell(int x, int y) {
        int distanceTo(Cell other) {
            return Math.abs(x - other.x()) + Math.abs(y - other.y());
        }
    }

    public GameSnapshot {
        fighters = List.copyOf(fighters);
        towers = Map.copyOf(towers);
    }

}
