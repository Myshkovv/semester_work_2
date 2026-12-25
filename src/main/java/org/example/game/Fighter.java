package org.example.game;

import org.example.game.GameSnapshot.Cell;

public record Fighter(Cell cell, int hp) {
    public static final int MAX_HP = 5;
    static final int DAMAGE = 1;

    public Fighter(Cell cell) {
        this(cell, MAX_HP);
    }

    Fighter moveTo(Cell destination) {
        return new Fighter(destination, hp);
    }

    Fighter takeDamage(int damage) {
        return new Fighter(cell, Math.max(0, hp - damage));
    }
}
