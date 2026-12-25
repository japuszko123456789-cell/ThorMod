package com.thormod.client;

import com.thormod.ThorMod;
import com.thormod.combat.AbilityManager.Action;
import com.thormod.combat.Phase;
import com.thormod.config.ThorConfig;
import com.thormod.item.ThorWeaponItem;
import com.thormod.item.WeaponType;
import com.thormod.network.Net;
import com.thormod.registry.ModRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** Input, local movement, ambience, camera shake and body lean. */
@Mod.EventBusSubscriber(modid = ThorMod.ID, value = Dist.CLIENT)
public final class ClientEvents {
    private static boolean jumpWasDown, sneakWasDown;
    private static long lastJumpPress = -100;
    private static final Map<Integer, WeaponLoop> HUMS = new HashMap<>();
    private static final Map<Integer, WeaponLoop> WINDS = new HashMap<>();

    // ---- left and right click ----

    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator() || event.getHand() != InteractionHand.MAIN_HAND
                || !(p.getMainHandItem().getItem() instanceof ThorWeaponItem)) return;
        // Sneak + click keeps normal Minecraft behaviour, except while flying (sneak means dive).
        if (p.isShiftKeyDown() && !ClientState.localPhase().airborne()) return;

        if (event.isAttack()) {
            Net.send(Action.PRIMARY);
        } else if (event.isUseItem()) {
            if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                    && interactive(mc, hit.getBlockPos())) return;
            Net.send(Action.THROW);
        } else {
            return;
        }
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private static boolean interactive(Minecraft mc, BlockPos pos) {
        BlockState s = mc.level.getBlockState(pos);
        return s.hasBlockEntity() || s.getMenuProvider(mc.level, pos) != null || s.getBlock() instanceof DoorBlock
                || s.getBlock() instanceof TrapDoorBlock || s.getBlock() instanceof FenceGateBlock
                || s.getBlock() instanceof ButtonBlock || s.getBlock() instanceof LeverBlock;
    }

    // ---- per tick ----

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        ClientState.ticks++;
        if (mc.level == null || mc.player == null) return;
        input(mc, mc.player);
        move(mc.player);
        for (Player p : mc.level.players()) ambience(mc, p);
        HUMS.values().removeIf(WeaponLoop::isStopped);
        WINDS.values().removeIf(WeaponLoop::isStopped);
    }

    private static void input(Minecraft mc, LocalPlayer p) {
        boolean jump = mc.screen == null && mc.options.keyJump.isDown();
        boolean sneak = mc.screen == null && mc.options.keyShift.isDown();
        Phase phase = ClientState.localPhase();
        if (jump && !jumpWasDown && phase == Phase.NONE && !p.isSpectator()
                && p.getMainHandItem().getItem() instanceof ThorWeaponItem) {
            if (ClientState.ticks - lastJumpPress <= ThorConfig.DOUBLE_TAP_TICKS.get()) {
                Net.send(Action.FLIGHT);
                lastJumpPress = -100;
            } else {
                lastJumpPress = ClientState.ticks;
            }
        }
        if (sneak && !sneakWasDown && phase.airborne()) Net.send(Action.DIVE);
        jumpWasDown = jump;
        sneakWasDown = sneak;
    }

    /** Player movement is client-driven in Minecraft, so the server's phase is acted on here. */
    private static void move(LocalPlayer p) {
        ClientState.Anim anim = ClientState.get(p.getId());
        if (anim.phase == Phase.NONE) return;
        float age = anim.age(0);
        WeaponType w = anim.weapon;
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 v = p.getDeltaMovement();
        if (anim.phase.airborne() && p.getAbilities().flying) {
            p.getAbilities().flying = false; // creative double-tap would otherwise fight the ability
            p.onUpdateAbilities();
        }
        switch (anim.phase) {
            case CHARGE -> {
                double speed = w == WeaponType.MJOLNIR ? 1.0 : 0.85;
                double y = age < 2 ? 0.55 : age < 8 ? v.y : -0.9;
                p.setDeltaMovement(look.x * speed, y, look.z * speed);
            }
            case LAUNCH -> {
                double y = w.stats().launchStrength.get() * Math.max(0.15, 1 - age / Phase.LAUNCH_TICKS);
                p.setDeltaMovement(v.x * 0.6, y, v.z * 0.6);
            }
            case HOVER -> {
                Vec3 left = new Vec3(look.z, 0, -look.x);
                Vec3 wish = look.scale(p.input.forwardImpulse).add(left.scale(p.input.leftImpulse));
                Vec3 h = new Vec3(v.x, 0, v.z).scale(0.7).add(wish.scale(0.18));
                // A slow sink keeps the vanilla server's anti-flying check satisfied.
                p.setDeltaMovement(h.x, -0.045, h.z);
            }
            case DIVE -> {
                Vec3 aim = p.getLookAngle();
                p.setDeltaMovement(aim.x * 0.9, -2.2 - (w.power - 1), aim.z * 0.9);
            }
            case LANDING -> p.setDeltaMovement(v.x * 0.2, v.y, v.z * 0.2);
            default -> { }
        }
    }

    private static void ambience(Minecraft mc, Player p) {
        boolean holding = p.getMainHandItem().getItem() instanceof ThorWeaponItem
                && !ThorWeaponItem.isThrown(p.getMainHandItem()) && !p.isSpectator();
        ClientState.Anim anim = ClientState.get(p.getId());
        if (holding && !HUMS.containsKey(p.getId())) {
            WeaponLoop hum = new WeaponLoop(p, false);
            HUMS.put(p.getId(), hum);
            mc.getSoundManager().play(hum);
        }
        if (anim.phase.airborne() && !WINDS.containsKey(p.getId())) {
            WeaponLoop wind = new WeaponLoop(p, true);
            WINDS.put(p.getId(), wind);
            mc.getSoundManager().play(wind);
        }
        if (!holding) return;

        ThorWeaponItem item = (ThorWeaponItem) p.getMainHandItem().getItem();
        boolean storm = mc.level.isThundering();
        RandomSource r = mc.level.random;
        if (r.nextInt(storm ? 35 : 90) == 0) {
            ClientHandlers.sound(p.position(), ModRegistry.CRACKLE.get(), 0.35F, 1.0F / item.type().power);
        }
        if (storm && r.nextInt(400) == 0) {
            ClientHandlers.sound(p.position(), ModRegistry.THUNDER.get(), 0.6F, 0.8F);
        }
        double density = ThorConfig.PARTICLE_DENSITY.get() * item.type().power * (storm ? 2 : 1);
        boolean own = p == mc.player && mc.options.getCameraType().isFirstPerson();
        if (!own && r.nextFloat() < 0.25 * density) {
            float yaw = p.yBodyRot * Mth.DEG_TO_RAD;
            mc.level.addParticle(ModRegistry.SPARK.get(), p.getX() - Mth.cos(yaw) * 0.45 + r.nextGaussian() * 0.15,
                    p.getY() + 0.8 + r.nextGaussian() * 0.2, p.getZ() - Mth.sin(yaw) * 0.45 + r.nextGaussian() * 0.15,
                    0, 0.02, 0);
        }
        if (anim.phase.airborne()) {
            double fall = anim.phase == Phase.DIVE ? 0.6 : -0.35; // streaks trail opposite the motion
            for (int i = 0; i < (int) Math.ceil(4 * density); i++) {
                mc.level.addParticle(ParticleTypes.CLOUD, p.getX() + r.nextGaussian() * 0.6,
                        p.getY() - (own ? 1.2 : 0) + r.nextDouble(), p.getZ() + r.nextGaussian() * 0.6, 0, fall, 0);
                mc.level.addParticle(ModRegistry.SPARK.get(), p.getX() + r.nextGaussian() * 0.5,
                        p.getY() + r.nextDouble() * (own ? 0.4 : 2), p.getZ() + r.nextGaussian() * 0.5, 0, fall * 0.4, 0);
            }
        }
    }

    // ---- camera and body ----

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float a = ClientState.shakeAmount((float) event.getPartialTick())
                * ThorConfig.CAMERA_SHAKE.get().floatValue();
        if (a <= 0) return;
        double t = ClientState.ticks + event.getPartialTick();
        event.setPitch(event.getPitch() + (float) Math.sin(t * 2.9) * a * 2.0F);
        event.setYaw(event.getYaw() + (float) Math.sin(t * 2.1 + 1) * a * 1.4F);
        event.setRoll(event.getRoll() + (float) Math.sin(t * 3.7 + 2) * a * 1.8F);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void leanStart(RenderPlayerEvent.Pre event) {
        event.getPoseStack().pushPose();
        Player p = event.getEntity();
        ClientState.Anim anim = ClientState.get(p.getId());
        float age = anim.age(event.getPartialTick());
        float lean = switch (anim.phase) {
            case CHARGE -> 25 * Math.min(1, age / 4);
            case LAUNCH -> -8 * Math.min(1, age / 4);
            case HOVER -> -8 + 14 * Math.min(1, age / 10);
            case DIVE -> 6 + 34 * Math.min(1, age / 5);
            case LANDING -> 35 * Math.max(0, 1 - age / Phase.LANDING_TICKS);
            default -> 0;
        };
        if (lean == 0) return;
        float yaw = Mth.rotLerp(event.getPartialTick(), p.yBodyRotO, p.yBodyRot);
        var pose = event.getPoseStack();
        pose.translate(0, 0.9, 0);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(lean));
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(yaw));
        pose.translate(0, -0.9, 0);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void leanEnd(RenderPlayerEvent.Post event) {
        event.getPoseStack().popPose();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientState.clear();
        LightningEffects.clear();
        HUMS.clear();
        WINDS.clear();
    }
}
