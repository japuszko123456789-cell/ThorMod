package com.thormod.item;

import com.thormod.config.ThorConfig;

public enum WeaponType {
    MJOLNIR("mjolnir", 0x3C78FF, 1.0F),
    STORMBREAKER("stormbreaker", 0x28C8FF, 1.45F);

    public final String id;
    /** Outer glow colour of this weapon's lightning. */
    public final int color;
    /** Visual and audio weight. */
    public final float power;

    WeaponType(String id, int color, float power) {
        this.id = id;
        this.color = color;
        this.power = power;
    }

    public ThorConfig.Stats stats() {
        return this == MJOLNIR ? ThorConfig.MJOLNIR : ThorConfig.STORMBREAKER;
    }

    public static WeaponType byOrdinal(int i) {
        return values()[Math.floorMod(i, values().length)];
    }
}
