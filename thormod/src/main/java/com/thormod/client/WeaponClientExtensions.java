package com.thormod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thormod.combat.Phase;
import com.thormod.item.ThorWeaponItem;
import com.thormod.item.WeaponType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * Animations without a library: a custom arm pose for third person and a hand transform for
 * first person. Both are computed from the current phase each frame, so nothing can get stuck.
 */
public class WeaponClientExtensions implements IClientItemExtensions {
    private static final HumanoidModel.ArmPose MJOLNIR_POSE = HumanoidModel.ArmPose.create(
            "THORMOD_MJOLNIR", false, WeaponClientExtensions::pose);
    private static final HumanoidModel.ArmPose STORM_POSE = HumanoidModel.ArmPose.create(
            "THORMOD_STORMBREAKER", false, WeaponClientExtensions::pose);

    private final WeaponType type;

    public WeaponClientExtensions(WeaponType type) {
        this.type = type;
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        if (hand != InteractionHand.MAIN_HAND) return null;
        return type == WeaponType.MJOLNIR ? MJOLNIR_POSE : STORM_POSE;
    }

    private static void pose(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        boolean right = arm == HumanoidArm.RIGHT;
        ModelPart main = right ? model.rightArm : model.leftArm;
        ModelPart off = right ? model.leftArm : model.rightArm;
        float s = right ? 1 : -1;
        float pt = Minecraft.getInstance().getFrameTime();
        ClientState.Anim anim = ClientState.get(entity.getId());
        float age = anim.age(pt);
        float thrown = ClientState.ticks - anim.thrownAt + pt;
        float caught = ClientState.ticks - anim.caughtAt + pt;
        boolean heavy = entity.getMainHandItem().getItem() instanceof ThorWeaponItem i
                && i.type() == WeaponType.STORMBREAKER;

        switch (anim.phase) {
            case CHARGE -> {
                // Wind up overhead, then bring it down.
                float x = age < 7 ? Mth.lerp(Math.min(1, age / 4), -0.3F, -3.0F)
                        : Mth.lerp(Math.min(1, (age - 7) / 3), -3.0F, -0.6F);
                blend(main, x, 0, 0.15F * s, 1);
                if (heavy) blend(off, x, -0.5F * s, -0.2F * s, 1);
                else blend(off, 0.7F, 0, -0.3F * s, 1);
            }
            case LAUNCH -> {
                float k = Math.min(1, age / 6);
                blend(main, -3.05F, 0, 0.1F * s, k);
                blend(off, 0.25F, 0, -0.35F * s, k);
            }
            case HOVER -> {
                float sway = Mth.sin(age * 0.15F) * 0.08F;
                blend(main, -2.6F + sway, 0, 0.55F * s, 1);
                blend(off, -0.2F, 0, -0.8F * s + sway, Math.min(1, age / 8));
            }
            case DIVE -> {
                float k = Math.min(1, age / 4);
                blend(main, -3.0F, 0, -0.1F * s, 1);
                if (heavy) blend(off, -2.8F, -0.4F * s, 0.2F * s, k);
                else blend(off, 0.9F, 0, -0.5F * s, k);
            }
            case LANDING -> {
                float k = age < 10 ? 1 : Math.max(0, 1 - (age - 10) / (Phase.LANDING_TICKS - 10));
                blend(main, -0.7F, -0.2F * s, 0.1F * s, k);
                blend(off, -0.4F, 0, -0.6F * s, k);
            }
            default -> {
                if (thrown < 8) {
                    float x = thrown < 2 ? -2.6F : Mth.lerp((thrown - 2) / 6, -2.6F, -0.4F);
                    blend(main, Mth.lerp(Math.min(1, thrown / 2), x, -1.2F), 0, 0.1F * s, 1);
                } else if (ThorWeaponItem.isThrown(entity.getMainHandItem())) {
                    blend(main, -1.45F, -0.1F * s, 0, 1); // hand held out, waiting for the return
                } else if (caught < 10) {
                    blend(main, -1.5F, 0, 0, 1 - caught / 10);
                } else if (heavy) {
                    main.xRot = main.xRot * 0.5F - 0.55F;
                    main.zRot += 0.12F * s;
                } else {
                    main.xRot = main.xRot * 0.5F - 0.25F;
                    main.zRot += 0.08F * s;
                }
            }
        }
    }

    private static void blend(ModelPart part, float x, float y, float z, float k) {
        k = Mth.clamp(k, 0, 1);
        part.xRot = Mth.lerp(k, part.xRot, x);
        part.yRot = Mth.lerp(k, part.yRot, y);
        part.zRot = Mth.lerp(k, part.zRot, z);
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partial, float equip, float swing) {
        ClientState.Anim anim = ClientState.get(player.getId());
        float age = anim.age(partial);
        float thrown = ClientState.ticks - anim.thrownAt + partial;
        float caught = ClientState.ticks - anim.caughtAt + partial;
        int s = arm == HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(s * 0.56F, -0.52F - equip * 0.6F, -0.72F);

        switch (anim.phase) {
            case CHARGE -> {
                float up = age < 7 ? Math.min(1, age / 4) : Math.max(0, 1 - (age - 7) / 2);
                float down = age < 7 ? 0 : Math.min(1, (age - 7) / 3);
                move(pose, -s * 0.15F * up, 0.35F * up - 0.2F * down, 0, 45 * up - 80 * down, 0);
            }
            case LAUNCH -> move(pose, -s * 0.1F, 0.3F * Math.min(1, age / 5), 0, 30 * Math.min(1, age / 5), 0);
            case HOVER -> move(pose, 0, 0.18F + Mth.sin(age * 0.15F) * 0.02F, 0, 20, s * 8);
            case DIVE -> move(pose, -s * 0.25F, 0.3F, 0, Mth.lerp(Math.min(1, age / 5), 30, -40), s * 10);
            case LANDING -> {
                float k = Math.max(0, 1 - age / Phase.LANDING_TICKS);
                move(pose, -s * 0.2F * k, -0.25F * k, 0, -75 * k, 0);
            }
            default -> {
                if (thrown < 6) {
                    float k = 1 - thrown / 6;
                    move(pose, 0, 0, -0.4F * k, -70 * k, 0);
                } else if (caught < 8) {
                    float k = 1 - caught / 8;
                    move(pose, 0, 0.1F * k, 0.15F * k, 25 * k, s * 15 * k);
                }
            }
        }
        return true;
    }

    private static void move(PoseStack pose, float x, float y, float z, float pitch, float roll) {
        pose.translate(x, y, z);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
    }
}
