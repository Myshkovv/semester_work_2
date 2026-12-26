package org.example.game;

import org.example.game.enums.BuildResult;
import org.example.game.enums.DeployResult;
import org.example.game.enums.FighterType;
import org.example.game.enums.Phase;
import org.example.game.enums.RemoveResult;
import org.example.game.enums.Tile;
import org.example.game.enums.TowerType;
import org.example.game.enums.Winner;
import org.example.game.model.Cell;
import org.example.game.model.Fighter;
import org.example.game.model.GameSnapshot;
import org.example.game.model.Tower;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

public final class GameState {
    public static final int BASE_MAX_HP = 12;
    public static final int MAX_DEPLOY_GROUP = 4;
    public static final int MAX_ROUNDS = 10;
    public static final int ROUND_DURATION_SECONDS = 30;

    private static final int COINS_PER_ROUND = 40;
    private static final int ATTACKER_ROUND_INCREASE = 20;

    private final GameMap map = new GameMap();
    private final Map<Cell, Tower> towers = new HashMap<>();
    private final List<Fighter> fighters = new ArrayList<>();
    private final Set<Cell> unconfirmedTowers = new HashSet<>();
    private final Set<Cell> spawns = new HashSet<>();
    private final CombatService combat;
    private final RoundManager rounds;
    private int defenderCoins = COINS_PER_ROUND;
    private int attackerCoins = COINS_PER_ROUND;

    public GameState() {
        this(1);
    }

    public GameState(int firstRoundId) {
        this(firstRoundId, System::nanoTime);
    }

    GameState(int firstRoundId, LongSupplier nanoTime) {
        rounds = new RoundManager(firstRoundId, nanoTime);
        Cell foundBase = null;
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                Tile tile = map.tileAt(x, y);
                if (tile == Tile.BASE) {
                    foundBase = new Cell(x, y);
                } else if (tile == Tile.SPAWN) {
                    spawns.add(new Cell(x, y));
                }
            }
        }
        if (foundBase == null) {
            throw new IllegalStateException("На карте нет базы");
        }
        combat = new CombatService(map, foundBase, towers, fighters);
    }

    public BuildResult build(Cell cell, TowerType type) {
        if (phase() != Phase.SETUP) {
            return BuildResult.BUILD_ONLY_IN_SETUP;
        }
        if (!map.contains(cell) || map.tileAt(cell.x(), cell.y()) != Tile.GROUND) {
            return BuildResult.INVALID_CELL;
        }
        if (towers.containsKey(cell)) {
            return BuildResult.OCCUPIED;
        }
        if (defenderCoins < type.price()) {
            return BuildResult.NO_TOWERS;
        }

        towers.put(cell, new Tower(cell, type));
        defenderCoins -= type.price();
        unconfirmedTowers.add(cell);
        return BuildResult.OK;
    }

    public RemoveResult removeTower(Cell cell) {
        Tower tower = towers.get(cell);
        if (tower == null) {
            return RemoveResult.NO_TOWER;
        }
        if (!unconfirmedTowers.remove(cell)) {
            return RemoveResult.TOWER_CONFIRMED;
        }

        towers.remove(cell);
        defenderCoins += tower.type().price();
        return RemoveResult.OK;
    }

    public boolean startBattle() {
        if (!rounds.startBattle()) {
            return false;
        }
        unconfirmedTowers.clear();
        return true;
    }

    public boolean endRound() {
        if (!rounds.endRound()) {
            return false;
        }
        fighters.clear();
        if (phase() == Phase.SETUP) {
            defenderCoins = COINS_PER_ROUND;
            attackerCoins = COINS_PER_ROUND + (rounds.roundNumber() - 1) * ATTACKER_ROUND_INCREASE;
        }
        return true;
    }

    public DeployResult deploy(Cell cell, int count, FighterType type) {
        if (phase() != Phase.BATTLE) {
            return DeployResult.BATTLE_NOT_STARTED;
        }
        if (!spawns.contains(cell)) {
            return DeployResult.INVALID_SPAWN;
        }
        if (count < 1 || count > MAX_DEPLOY_GROUP) {
            return DeployResult.INVALID_GROUP_SIZE;
        }
        int cost = count * type.price();
        if (cost > attackerCoins) {
            return DeployResult.NO_FIGHTERS;
        }

        Set<Cell> occupied = combat.occupiedByFighters();
        if (occupied.contains(cell)) {
            return DeployResult.SPAWN_OCCUPIED;
        }

        List<Cell> positions = spawns.stream()
                .filter(spawn -> !occupied.contains(spawn))
                .sorted(Comparator.comparingInt(cell::distanceTo)
                        .thenComparingInt(Cell::y)
                        .thenComparingInt(Cell::x))
                .limit(count)
                .toList();
        if (positions.size() < count) {
            return DeployResult.NOT_ENOUGH_SPAWNS;
        }

        for (Cell position : positions) {
            fighters.add(new Fighter(position, type));
        }
        attackerCoins -= cost;
        return DeployResult.OK;
    }

    public boolean updateTimer() {
        return switch (rounds.updateTimer()) {
            case UNCHANGED -> false;
            case CHANGED -> true;
            case TIME_UP -> endRound();
        };
    }

    public boolean tick() {
        boolean timerChanged = updateTimer();
        if (phase() != Phase.BATTLE || fighters.isEmpty()) {
            return timerChanged;
        }
        boolean combatChanged = combat.tick();
        if (combat.baseHp() == 0) {
            rounds.finishMatch(Winner.ATTACKER);
        }
        return timerChanged || combatChanged;
    }

    public Phase phase() {
        return rounds.phase();
    }

    public int roundId() {
        return rounds.roundId();
    }

    public GameSnapshot snapshot(int players) {
        return new GameSnapshot(phase(), roundId(), rounds.roundNumber(), players, defenderCoins, attackerCoins,
                combat.baseHp(), rounds.secondsLeft(), rounds.winner(), fighters, towers);
    }
}
