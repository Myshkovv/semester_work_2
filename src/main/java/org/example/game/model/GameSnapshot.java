package org.example.game.model;

import org.example.game.enums.Phase;
import org.example.game.enums.Winner;

import java.util.List;
import java.util.Map;

public record GameSnapshot(Phase phase, int roundId, int round, int players, int defenderCoins, int attackerCoins,
                           int baseHp, int secondsLeft, Winner winner, List<Fighter> fighters, Map<Cell, Tower> towers) {
    public GameSnapshot {
        fighters = List.copyOf(fighters);
        towers = Map.copyOf(towers);
    }
}
