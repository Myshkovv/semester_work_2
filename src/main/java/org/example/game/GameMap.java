package org.example.game;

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