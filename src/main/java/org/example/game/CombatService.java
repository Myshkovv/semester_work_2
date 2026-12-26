package org.example.game;

import org.example.game.model.Cell;
import org.example.game.model.Fighter;
import org.example.game.model.Tower;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CombatService {
    private final Cell base;
    private final PathFinder pathFinder;
    private final Map<Cell, Tower> towers;
    private final List<Fighter> fighters;
    private int baseHp = GameState.BASE_MAX_HP;

    CombatService(GameMap map, Cell base, Map<Cell, Tower> towers, List<Fighter> fighters) {
        this.base = base;
        this.pathFinder = new PathFinder(map, base);
        this.towers = towers;
        this.fighters = fighters;
    }

    int baseHp() {
        return baseHp;
    }

    boolean tick() {
        boolean shot = fireTowers();
        boolean acted = actFighters();
        return shot || acted;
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
        for (int i = 0; i < fighters.size() && baseHp > 0; i++) {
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

    Set<Cell> occupiedByFighters() {
        Set<Cell> occupied = new HashSet<>();
        for (Fighter fighter : fighters) {
            occupied.add(fighter.cell());
        }
        return occupied;
    }

    private void attack(Cell target, int damage) {
        if (target.equals(base)) {
            baseHp = Math.max(0, baseHp - damage);
            return;
        }

        Tower damaged = towers.get(target).takeDamage(damage);
        if (damaged.hp() == 0) {
            towers.remove(target);
        } else {
            towers.put(target, damaged);
        }
    }
}
