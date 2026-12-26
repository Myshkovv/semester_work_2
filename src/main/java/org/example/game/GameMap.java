package org.example.game;

import org.example.game.GameSnapshot.Cell;

import java.util.List;

public final class GameMap {
    public enum Tile {
        GROUND, MOUNTAIN, BASE, SPAWN
    }

    private static final List<String> ROWS = List.of(
            "SSSSSSSSSSSSSSSSSSSSSSSS",
            "S....###........##.....S",
            "S.............####.....S",
            "S...#####.....##.......S",
            "S...###................S",
            "S...#..........#####...S",
            "S........#......###....S",
            "S.......#####..........S",
            "S......................S",
            "S...#####.........##...S",
            "S....##.........####...S",
            "S..........B...........S",
            "S......................S",
            "S.....#####............S",
            "S......##......#####...S",
            "S......#.........###...S",
            "S....#####.........###.S",
            "S........####..........S",
            "S......................S",
            "S......................S",
            "S..####......####......S",
            "S.###.........###......S",
            "S##....................S",
            "SSSSSSSSSSSSSSSSSSSSSSSS"
    );

    public int width() {
        return ROWS.getFirst().length();
    }

    public int height() {
        return ROWS.size();
    }

    boolean contains(Cell cell) {
        return cell.x() >= 0 && cell.x() < width()
                && cell.y() >= 0 && cell.y() < height();
    }

    public Tile tileAt(int x, int y) {
        return switch (ROWS.get(y).charAt(x)) {
            case '.' -> Tile.GROUND;
            case '#' -> Tile.MOUNTAIN;
            case 'B' -> Tile.BASE;
            case 'S' -> Tile.SPAWN;
            default -> throw new IllegalStateException("Неизвестный символ карты");
        };
    }
}