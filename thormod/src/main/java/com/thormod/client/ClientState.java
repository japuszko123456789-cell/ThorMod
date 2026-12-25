package com.thormod.client;

import com.thormod.combat.Phase;
import com.thormod.item.WeaponType;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Map;

/** Client mirror of ability state, plus animation timers. */
public final class ClientState {
    public static final class Anim {
        public Phase phase = Phase.NONE;
        public WeaponType weapon = WeaponType.MJOLNIR;
        public long phaseStart, thrownAt = -100, caughtAt = -100;

        public float age(float partial) {
            return ticks - phaseStart + partial;
        }
    }

    public static long ticks;
    private static final Map<Integer, Anim> ANIMS = new HashMap<>();
    private static float shakeStrength;
    private static long shakeEnd;
    private static int shakeLength = 1;

    public static Anim get(int entityId) {
        return ANIMS.computeIfAbsent(entityId, k -> new Anim());
    }

    public static Phase phase(int entityId) {
        Anim a = ANIMS.get(entityId);
        return a == null ? Phase.NONE : a.phase;
    }

    public static Phase localPhase() {
        var p = Minecraft.getInstance().player;
        return p == null ? Phase.NONE : phase(p.getId());
    }

    static void set(int id, Phase phase, WeaponType weapon) {
        Anim a = get(id);
        a.phase = phase;
        a.weapon = weapon;
        a.phaseStart = ticks;
    }

    static void thrown(int id) {
        get(id).thrownAt = ticks;
    }

    static void caught(int id) {
        get(id).caughtAt = ticks;
    }

    static void shake(float strength, int length) {
        if (strength >= shakeAmount(0)) {
            shakeStrength = strength;
            shakeLength = Math.max(1, length);
            shakeEnd = ticks + shakeLength;
        }
    }

    public static float shakeAmount(float partial) {
        float left = shakeEnd - ticks - partial;
        return left <= 0 ? 0 : shakeStrength * left / shakeLength;
    }

    public static void clear() {
        ANIMS.clear();
        shakeEnd = 0;
    }
}
