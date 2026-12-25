package com.thormod.client;

import com.thormod.ThorMod;
import com.thormod.combat.Phase;
import com.thormod.item.ThorWeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Power panel shown while Mjolnir is held: abilities, keys, cooldowns and flight energy. */
@Mod.EventBusSubscriber(modid = ThorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ThorHud {
    private static final int W = 138, H = 106;
    private static float shown, lastTime;

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("thor_hud", ThorHud::render);
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.options.renderDebug || mc.player.isSpectator()) return;
        boolean holding = mc.player.getMainHandItem().getItem() instanceof ThorWeaponItem;
        float now = ClientState.ticks + partial;
        float dt = Mth.clamp(now - lastTime, 0, 5);
        lastTime = now;
        shown += ((holding ? 1 : 0) - shown) * (1 - (float) Math.exp(-dt * 0.4F));
        if (shown < 0.02F) return;

        ClientState.Anim a = ClientState.get(mc.player.getId());
        Font font = mc.font;
        int x = width - (int) ((W + 8) * shown); // slides in from the right
        int y = Math.max(4, height - H - 46);
        float pulse = 0.5F + 0.5F * Mth.sin(now * 0.15F);
        boolean active = a.phase != Phase.NONE;

        // frame
        g.fillGradient(x, y, x + W, y + H, 0xD00A1426, 0xE0040810);
        g.fill(x, y, x + W, y + 1, 0xFF6FB6FF);
        g.fill(x, y + H - 1, x + W, y + H, 0x806FB6FF);
        g.fill(x, y, x + 2, y + H, argb(active ? 255 : 150 + (int) (80 * pulse), 0x4AA0FF));
        corner(g, x + W - 8, y, 8, 0xFFE8F6FF);

        // title and status
        g.drawString(font, "M J O L N I R", x + 9, y + 7, 0xFFEAF6FF, true);
        boolean away = holding && ThorWeaponItem.isThrown(mc.player.getMainHandItem());
        String status = switch (a.phase) {
            case CHARGE -> "THUNDER CHARGE";
            case LAUNCH -> "ASCENDING";
            case HOVER -> "IN FLIGHT";
            case DIVE -> "GOD SLAM";
            case LANDING -> "IMPACT";
            default -> away ? "RETURNING..." : "WORTHY";
        };
        g.drawString(font, status, x + 9, y + 18, active ? 0xFFFFFFFF : 0xFF7FC4FF, false);
        jaggedLine(g, x + 9, y + 29, W - 18, now);

        row(g, font, x, y + 36, "Thunder Slam", key(mc.options.keyAttack.getTranslatedKeyMessage().getString()),
                "charge", partial, a.phase == Phase.CHARGE);
        row(g, font, x, y + 55, "Hammer Throw", key(mc.options.keyUse.getTranslatedKeyMessage().getString()),
                "throw", partial, away);
        row(g, font, x, y + 74, "Flight", "2x " + key(mc.options.keyJump.getTranslatedKeyMessage().getString()),
                "flight", partial, a.phase.airborne());

        // flight energy
        float energy = 0;
        if (a.phase == Phase.HOVER) {
            energy = 1 - a.age(partial) / a.weapon.stats().flightDuration.get();
        } else if (a.phase == Phase.LAUNCH) {
            energy = 1;
        }
        g.fill(x + 9, y + 96, x + W - 9, y + 99, 0xFF101C30);
        if (energy > 0) {
            int end = x + 9 + (int) ((W - 18) * Mth.clamp(energy, 0, 1));
            g.fillGradient(x + 9, y + 96, end, y + 99, 0xFFBFE6FF, 0xFF2D7BFF);
        }
    }

    private static void row(GuiGraphics g, Font font, int x, int y, String name, String key, String ability,
                            float partial, boolean active) {
        float left = ClientState.cooldownFraction(ability, partial);
        boolean ready = left <= 0;

        // diamond indicator
        int color = active ? 0xFFFFFFFF : ready ? 0xFF55B4FF : 0xFF34425C;
        for (int i = -3; i <= 3; i++) {
            int half = 3 - Math.abs(i);
            g.fill(x + 12 - half, y + 6 + i, x + 13 + half, y + 7 + i, color);
        }

        g.drawString(font, name, x + 21, y, ready || active ? 0xFFE6F2FF : 0xFF7B879C, false);
        String right = active ? "ACTIVE" : ready ? "READY"
                : String.format(java.util.Locale.ROOT, "%.1fs", ClientState.cooldownSeconds(ability, partial));
        g.drawString(font, right, x + W - 8 - font.width(right), y + 9,
                active ? 0xFFFFFFFF : ready ? 0xFF6FD0FF : 0xFFFFB45E, false);
        g.drawString(font, key, x + 21, y + 9, 0xFF5F7497, false);

        // recharge bar
        int length = W - 29;
        g.fill(x + 21, y + 17, x + 21 + length, y + 18, 0xFF17233A);
        float fill = active ? 1 : 1 - left;
        g.fill(x + 21, y + 17, x + 21 + (int) (length * fill), y + 18, ready || active ? 0xFF55B4FF : 0xFFFF9A3C);
    }

    private static String key(String name) {
        return name.replace("Left Button", "LMB").replace("Right Button", "RMB");
    }

    private static int argb(int alpha, int rgb) {
        return alpha << 24 | rgb;
    }

    private static void corner(GuiGraphics g, int x, int y, int size, int color) {
        for (int i = 0; i < size; i++) g.fill(x + i, y + i, x + size, y + i + 1, color);
    }

    private static void jaggedLine(GuiGraphics g, int x, int y, int length, float now) {
        java.util.Random r = new java.util.Random((long) (now / 3));
        int previous = y;
        for (int i = 0; i < length; i += 4) {
            int next = y + r.nextInt(3) - 1;
            g.fill(x + i, Math.min(previous, next), x + i + 1, Math.max(previous, next) + 1, 0xFF3C78FF);
            g.fill(x + i + 1, next, x + Math.min(i + 4, length), next + 1, 0xFF8FD0FF);
            previous = next;
        }
    }
}
