package org.example.game.enums;

public enum TowerType {
    BASIC(20, 5, 2, 2),
    WATCH(20, 5, 1, 4);

    private final int price;
    private final int maxHp;
    private final int damage;
    private final int range;

    TowerType(int price, int maxHp, int damage, int range) {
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
