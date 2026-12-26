package org.example.game.model;

import org.example.game.enums.FighterType;

public record Fighter(Cell cell, FighterType type, int hp) {
    public Fighter(Cell cell, FighterType type) {
        this(cell, type, type.maxHp());
    }

    public Fighter moveTo(Cell destination) {
        return new Fighter(destination, type, hp);
    }

    public Fighter takeDamage(int damage) {
        return new Fighter(cell, type, Math.max(0, hp - damage));
    }
}
