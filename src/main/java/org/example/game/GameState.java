package org.example.game;

import org.example.game.GameMap.Tile;
import org.example.game.GameSnapshot.Cell;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameSnapshot.Winner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public final class GameState {
    public static final int BASE_MAX_HP = 12;
    public static final int MAX_DEPLOY_GROUP = 4;
    public static final int MAX_ROUNDS = 10;
    public static final int ROUND_DURATION_SECONDS = 30;

    public enum BuildResult {
        OK, BUILD_ONLY_IN_SETUP, INVALID_CELL, OCCUPIED, NO_TOWERS
    }

    public enum RemoveResult {
        OK, NO_TOWER, TOWER_CONFIRMED
    }

    public enum DeployResult {
        OK, BATTLE_NOT_STARTED, INVALID_SPAWN, INVALID_GROUP_SIZE,
        SPAWN_OCCUPIED, NO_FIGHTERS, NOT_ENOUGH_SPAWNS
    }

    private static final int COINS_PER_ROUND = 40;
    private static final long ATTACK_INTRO_NANOS = TimeUnit.SECONDS.toNanos(2);
    private static final long NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);

    private final GameMap map = new GameMap();
    private final Map<Cell, Tower> towers = new HashMap<>();
    private final List<Fighter> fighters = new ArrayList<>();
    private final Set<Cell> unconfirmedTowers = new HashSet<>();
    private final Set<Cell> spawns = new HashSet<>();
    private final Cell base;
    private final PathFinder pathFinder;
    private final LongSupplier nanoTime;
    private Phase phase = Phase.SETUP;
    private final int firstRoundId;
    private int roundId;
    private int defenderCoins = COINS_PER_ROUND;
    private int attackerCoins = COINS_PER_ROUND;
    private int baseHp = BASE_MAX_HP;
    private long phaseDeadline;
    private int secondsLeft;
    private Winner winner;

    public GameState() {
        this(1);
    }

    public GameState(int firstRoundId) {
        this(firstRoundId, System::nanoTime);
    }

    GameState(int firstRoundId, LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        this.firstRoundId = firstRoundId;
        roundId = firstRoundId;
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
        base = foundBase;
        pathFinder = new PathFinder(map, base);
    }

    public BuildResult build(Cell cell, Tower.Type type) {
        if (phase != Phase.SETUP) {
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
        if (phase != Phase.SETUP) {
            return false;
        }
        phase = Phase.ATTACK_INTRO;
        phaseDeadline = nanoTime.getAsLong() + ATTACK_INTRO_NANOS;
        unconfirmedTowers.clear();
        return true;
    }

    public boolean endRound() {
        if (phase != Phase.BATTLE) {
            return false;
        }
        fighters.clear();
        secondsLeft = 0;
        if (roundNumber() == MAX_ROUNDS) {
            finishMatch(Winner.DEFENDER);
            return true;
        }
        defenderCoins = COINS_PER_ROUND;
        attackerCoins = COINS_PER_ROUND;
        roundId++;
        phase = Phase.SETUP;
        return true;
    }

    public DeployResult deploy(Cell cell, int count, Fighter.Type type) {
        if (phase != Phase.BATTLE) {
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

        Set<Cell> occupied = occupiedByFighters();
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
        if (phase == Phase.ATTACK_INTRO) {
            long now = nanoTime.getAsLong();
            if (phaseDeadline - now > 0) {
                return false;
            }
            phase = Phase.BATTLE;
            secondsLeft = ROUND_DURATION_SECONDS;
            phaseDeadline = now + TimeUnit.SECONDS.toNanos(ROUND_DURATION_SECONDS);
            return true;
        }

        if (phase != Phase.BATTLE) {
            return false;
        }
        long nanosLeft = phaseDeadline - nanoTime.getAsLong();
        if (nanosLeft <= 0) {
            return endRound();
        }

        int remaining = (int) ((nanosLeft + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
        if (remaining == secondsLeft) {
            return false;
        }
        secondsLeft = remaining;
        return true;
    }

    public boolean tick() {
        boolean timerChanged = updateTimer();
        if (phase != Phase.BATTLE || fighters.isEmpty()) {
            return timerChanged;
        }
        boolean shot = fireTowers();
        boolean acted = actFighters();
        return timerChanged || shot || acted;
    }

    private boolean fireTowers() {
        int[] incoming = new int[fighters.size()];
        for (Tower tower : towers.values()) {
            int target = -1;
            int nearest = Integer.MAX_VALUE;
            for (int i = 0; i < fighters.size(); i++) {
                Cell cell = fighters.get(i).cell();
                int distance = tower.cell().distanceTo(cell);
                if (distance < nearest && tower.covers(cell)) {
                    nearest = distance;
                    target = i;
                }
            }
            if (target >= 0) {
                incoming[target] += tower.type().damage();
            }
        }

        boolean changed = false;
        for (int i = incoming.length - 1; i >= 0; i--) {
            if (incoming[i] == 0) {
                continue;
            }
            Fighter wounded = fighters.get(i).takeDamage(incoming[i]);
            if (wounded.hp() == 0) {
                fighters.remove(i);
            } else {
                fighters.set(i, wounded);
            }
            changed = true;
        }
        return changed;
    }

    private boolean actFighters() {
        Set<Cell> occupied = occupiedByFighters();
        Set<Cell> towerCells = towers.keySet();
        boolean changed = false;
        for (int i = 0; i < fighters.size() && phase == Phase.BATTLE; i++) {
            Fighter fighter = fighters.get(i);
            Cell position = fighter.cell();
            Cell target = pathFinder.adjacentTarget(position, towerCells);
            if (target != null) {
                attack(target, fighter.type().damage());
                changed = true;
                continue;
            }

            Cell next = pathFinder.findNextStep(position, towerCells);
            if (!next.equals(position) && !occupied.contains(next)) {
                occupied.remove(position);
                occupied.add(next);
                fighters.set(i, fighter.moveTo(next));
                changed = true;
            }
        }
        return changed;
    }

    private Set<Cell> occupiedByFighters() {
        Set<Cell> occupied = new HashSet<>();
        for (Fighter fighter : fighters) {
            occupied.add(fighter.cell());
        }
        return occupied;
    }

    private void attack(Cell target, int damage) {
        if (target.equals(base)) {
            baseHp = Math.max(0, baseHp - damage);
            if (baseHp == 0) {
                finishMatch(Winner.ATTACKER);
            }
            return;
        }

        Tower damaged = towers.get(target).takeDamage(damage);
        if (damaged.hp() == 0) {
            towers.remove(target);
        } else {
            towers.put(target, damaged);
        }
    }

    private void finishMatch(Winner winner) {
        this.winner = winner;
        secondsLeft = 0;
        phase = Phase.FINISHED;
    }

    public Phase phase() {
        return phase;
    }

    public int roundId() {
        return roundId;
    }

    public GameSnapshot snapshot(int players) {
        return new GameSnapshot(phase, roundId, roundNumber(), players, defenderCoins, attackerCoins,
                baseHp, secondsLeft, winner, fighters, towers);
    }

    private int roundNumber() {
        return roundId - firstRoundId + 1;
    }
}
