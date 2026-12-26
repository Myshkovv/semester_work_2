package org.example.game.enums;

public enum FighterType {
    BASIC(10, 5, 1),
    HEAVY(20, 8, 2);

    private final int price;
    private final int maxHp;
    private final int damage;

    FighterType(int price, int maxHp, int damage) {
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
