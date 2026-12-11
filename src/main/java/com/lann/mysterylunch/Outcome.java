package com.lann.mysterylunch;

import java.util.Locale;

public enum Outcome {
    DEADLY_POISON(20),
    POISON(70),
    NO_HUNGER(3),
    ROTTEN(5),
    NORMAL(1.5),
    FULL(0.4),
    ALL_BUFFS(0.1);

    final double defaultWeight;

    Outcome(double defaultWeight) {
        this.defaultWeight = defaultWeight;
    }

    String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
