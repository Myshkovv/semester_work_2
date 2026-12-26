package org.example.game.model;

import org.example.game.enums.TowerType;

public record Tower(Cell cell, TowerType type, int hp) {
    public Tower(Cell cell, TowerType type) {
        this(cell, type, type.maxHp());
    }

    public boolean covers(Cell target) {
        return cell.distanceTo(target) <= type.range();
    }

    public Tower takeDamage(int damage) {
        return new Tower(cell, type, Math.max(0, hp - damage));
    }
}
