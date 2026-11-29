package com.example.simscraft;

public enum Skill {
    MINING("Шахтёрство"),
    WOODCUTTING("Лесорубство"),
    GARDENING("Садоводство"),
    COMBAT("Бой"),
    CHARISMA("Харизма");

    public final String title;

    Skill(String title) {
        this.title = title;
    }
}
