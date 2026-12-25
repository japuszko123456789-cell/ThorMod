package com.thormod.combat;

/** Ability state. The server owns it and clients only mirror it. */
public enum Phase {
    NONE, CHARGE, LAUNCH, HOVER, DIVE, LANDING;

    public static final int LAUNCH_TICKS = 18;
    public static final int LANDING_TICKS = 16;

    public boolean airborne() {
        return this == LAUNCH || this == HOVER || this == DIVE;
    }
}
