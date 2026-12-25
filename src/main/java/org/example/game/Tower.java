package org.example.game;

import org.example.game.GameSnapshot.Cell;

public record Tower(Cell cell, int hp) {
    public static final int MAX_HP = 8;
    static final int DAMAGE = 1;
    static final int RANGE = 3;

    public Tower(Cell cell) {
        this(cell, MAX_HP);
    }

    Tower takeDamage(int damage) {
        return new Tower(cell, Math.max(0, hp - damage));
    }
}
