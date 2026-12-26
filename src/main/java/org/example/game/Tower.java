package org.example.game;

import org.example.game.GameSnapshot.Cell;

public record Tower(Cell cell, Type type, int hp) {
    public enum Type {
        BASIC(20, 5, 2, 2),
        WATCH(20, 5, 1, 4);

        private final int price;
        private final int maxHp;
        private final int damage;
        private final int range;

        Type(int price, int maxHp, int damage, int range) {
            this.price = price;
            this.maxHp = maxHp;
            this.damage = damage;
            this.range = range;
        }

        public int price() {
            return price;
        }

        public int maxHp() {
            return maxHp;
        }

        public int damage() {
            return damage;
        }

        public int range() {
            return range;
        }
    }

    public Tower(Cell cell, Type type) {
        this(cell, type, type.maxHp());
    }

    public boolean covers(Cell target) {
        return cell.distanceTo(target) <= type.range();
    }

    Tower takeDamage(int damage) {
        return new Tower(cell, type, Math.max(0, hp - damage));
    }
}
