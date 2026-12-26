package org.example.game;

import org.example.game.GameMap.Tile;
import org.example.game.GameSnapshot.Cell;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class PathFinder {
    private static final List<Cell> DIRECTIONS = List.of(
            new Cell(1, 0), new Cell(0, 1), new Cell(-1, 0), new Cell(0, -1)
    );

    private final GameMap map;
    private final Cell base;

    PathFinder(GameMap map, Cell base) {
        this.map = map;
        this.base = base;
    }

    Cell findNextStep(Cell start, Set<Cell> towerCells) {
        ArrayDeque<Cell> queue = new ArrayDeque<>();
        Map<Cell, Cell> firstSteps = new HashMap<>();
        queue.addLast(start);
        firstSteps.put(start, start);

        while (!queue.isEmpty()) {
            Cell current = queue.removeFirst();
            Cell firstStep = firstSteps.get(current);
            if (adjacentTarget(current, towerCells) != null) {
                return firstStep;
            }
            for (Cell direction : DIRECTIONS) {
                Cell next = offset(current, direction);
                if (isWalkable(next, towerCells) && !firstSteps.containsKey(next)) {
                    firstSteps.put(next, current.equals(start) ? next : firstStep);
                    queue.addLast(next);
                }
            }
        }
        return start;
    }

    Cell adjacentTarget(Cell cell, Set<Cell> towerCells) {
        for (Cell direction : DIRECTIONS) {
            Cell neighbor = offset(cell, direction);
            if (neighbor.equals(base) || towerCells.contains(neighbor)) {
                return neighbor;
            }
        }
        return null;
    }

    private boolean isWalkable(Cell cell, Set<Cell> towerCells) {
        if (!map.contains(cell) || towerCells.contains(cell)) {
            return false;
        }
        Tile tile = map.tileAt(cell.x(), cell.y());
        return tile == Tile.GROUND || tile == Tile.SPAWN;
    }

    private static Cell offset(Cell cell, Cell direction) {
        return new Cell(cell.x() + direction.x(), cell.y() + direction.y());
    }
}
