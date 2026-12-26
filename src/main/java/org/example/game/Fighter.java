package org.example.game;

import org.example.game.GameSnapshot.Cell;

public record Fighter(Cell cell, Type type, int hp) {
    public enum Type {
        BASIC(10, 5, 1),
        HEAVY(20, 8, 2);

        private final int price;
        private final int maxHp;
        private final int damage;

        Type(int price, int maxHp, int damage) {
            this.price = price;
            this.maxHp = maxHp;
            this.damage = damage;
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
    }

    public Fighter(Cell cell, Type type) {
        this(cell, type, type.maxHp());
    }

    Fighter moveTo(Cell destination) {
        return new Fighter(destination, type, hp);
    }

    Fighter takeDamage(int damage) {
        return new Fighter(cell, type, Math.max(0, hp - damage));
    }
}
