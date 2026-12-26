package org.example.game.model;

public record Cell(int x, int y) {
    public int distanceTo(Cell other) {
        return Math.abs(x - other.x()) + Math.abs(y - other.y());
    }
}
