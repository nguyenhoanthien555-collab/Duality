package com.ember.duality.balance;

public enum BalanceZone {
    DARK_OVERLOAD,
    DARK_LEANING,
    PERFECT_BALANCE,
    LIGHT_LEANING,
    LIGHT_OVERLOAD;

    public static BalanceZone fromValue(int balance) {
        if (balance >= 90) return LIGHT_OVERLOAD;
        if (balance >= 11) return LIGHT_LEANING;
        if (balance >= -10) return PERFECT_BALANCE;
        if (balance >= -89) return DARK_LEANING;
        return DARK_OVERLOAD;
    }
}
