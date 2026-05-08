package com.entitydamage.entitydamage.common;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.Map;

public final class VoxelPoseHelper {
    private static final float MODEL_TO_WORLD_SCALE = 1.0F / 16.0F;
    private static final float MODEL_FEET_Y = 24.0F;

    private VoxelPoseHelper() {
    }

    public static BodyPose capture(Player player) {
        if (player.level().isClientSide()) {
            VoxelPoseSnapshot renderedPose = VoxelPoseSyncManager.clientPose(player.getUUID(), player.level().getGameTime());
            if (renderedPose != null) {
                return capture(renderedPose);
            }
        } else {
            BodyPose serverPose = VoxelPoseSyncManager.serverPose(player.getUUID(), player.level().getGameTime());
            if (serverPose != null) {
                return serverPose;
            }
        }
        return captureAuthoritative(player);
    }

    public static BodyPose captureAuthoritative(Player player) {
        float limbSwingAmount = Math.min(player.walkAnimation.speed(1.0F), 1.0F);
        float limbSwing = player.walkAnimation.position(1.0F);
        float ageInTicks = player.tickCount + 1.0F;
        float swimAmount = player.getSwimAmount(1.0F);
        float headYaw = Mth.wrapDegrees(player.getYHeadRot() - player.yBodyRot) * Mth.DEG_TO_RAD;
        float headPitch = player.getXRot() * Mth.DEG_TO_RAD;
        boolean crouching = player.isCrouching();
        boolean fallFlying = player.getFallFlyingTicks() > 4;
        boolean visuallySwimming = player.isVisuallySwimming();

        PartState head = new PartState(0.0F, 0.0F, 0.0F);
        head.yRot = headYaw;
        if (fallFlying) {
            head.xRot = -Mth.PI / 4.0F;
        } else if (swimAmount > 0.0F) {
            head.xRot = visuallySwimming
                    ? rotlerpRad(swimAmount, head.xRot, -Mth.PI / 4.0F)
                    : rotlerpRad(swimAmount, head.xRot, headPitch);
        } else {
            head.xRot = headPitch;
        }

        PartState body = new PartState(0.0F, 0.0F, 0.0F);
        PartState rightArm = new PartState(-5.0F, 2.0F, 0.0F);
        PartState leftArm = new PartState(5.0F, 2.0F, 0.0F);
        PartState rightLeg = new PartState(-1.9F, 12.0F, 0.0F);
        PartState leftLeg = new PartState(1.9F, 12.0F, 0.0F);

        body.yRot = 0.0F;
        rightArm.z = 0.0F;
        rightArm.x = -5.0F;
        leftArm.z = 0.0F;
        leftArm.x = 5.0F;

        float movementScale = 1.0F;
        if (fallFlying) {
            movementScale = (float) player.getDeltaMovement().lengthSqr() / 0.2F;
            movementScale *= movementScale * movementScale;
        }
        if (movementScale < 1.0F) {
            movementScale = 1.0F;
        }

        rightArm.xRot = Mth.cos(limbSwing * 0.6662F + Mth.PI) * 2.0F * limbSwingAmount * 0.5F / movementScale;
        leftArm.xRot = Mth.cos(limbSwing * 0.6662F) * 2.0F * limbSwingAmount * 0.5F / movementScale;
        rightArm.zRot = 0.0F;
        leftArm.zRot = 0.0F;
        rightLeg.xRot = Mth.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount / movementScale;
        leftLeg.xRot = Mth.cos(limbSwing * 0.6662F + Mth.PI) * 1.4F * limbSwingAmount / movementScale;
        rightLeg.yRot = 0.005F;
        leftLeg.yRot = -0.005F;
        rightLeg.zRot = 0.005F;
        leftLeg.zRot = -0.005F;

        if (player.isPassenger()) {
            rightArm.xRot += -Mth.PI / 5.0F;
            leftArm.xRot += -Mth.PI / 5.0F;
            rightLeg.xRot = -1.4137167F;
            rightLeg.yRot = Mth.PI / 10.0F;
            rightLeg.zRot = 0.07853982F;
            leftLeg.xRot = -1.4137167F;
            leftLeg.yRot = -Mth.PI / 10.0F;
            leftLeg.zRot = -0.07853982F;
        }

        rightArm.yRot = 0.0F;
        leftArm.yRot = 0.0F;

        ArmPose mainArmPose = getArmPose(player, InteractionHand.MAIN_HAND);
        ArmPose offArmPose = getArmPose(player, InteractionHand.OFF_HAND);
        if (mainArmPose.twoHanded) {
            offArmPose = player.getOffhandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
        }

        boolean rightMainArm = player.getMainArm() == HumanoidArm.RIGHT;
        ArmPose rightArmPose = rightMainArm ? mainArmPose : offArmPose;
        ArmPose leftArmPose = rightMainArm ? offArmPose : mainArmPose;

        if (player.isUsingItem()) {
            boolean usingMainHand = player.getUsedItemHand() == InteractionHand.MAIN_HAND;
            if (usingMainHand == rightMainArm) {
                poseRightArm(player, head, rightArm, leftArm, rightArmPose);
            } else {
                poseLeftArm(player, head, rightArm, leftArm, leftArmPose);
            }
        } else {
            boolean oppositeArmTwoHanded = rightMainArm ? leftArmPose.twoHanded : rightArmPose.twoHanded;
            if (rightMainArm != oppositeArmTwoHanded) {
                poseLeftArm(player, head, rightArm, leftArm, leftArmPose);
                poseRightArm(player, head, rightArm, leftArm, rightArmPose);
            } else {
                poseRightArm(player, head, rightArm, leftArm, rightArmPose);
                poseLeftArm(player, head, rightArm, leftArm, leftArmPose);
            }
        }

        applyAttackPose(player, head, body, rightArm, leftArm);

        if (crouching) {
            body.xRot = 0.5F;
            rightArm.xRot += 0.4F;
            leftArm.xRot += 0.4F;
            rightLeg.z = 4.0F;
            leftLeg.z = 4.0F;
            rightLeg.y = 12.2F;
            leftLeg.y = 12.2F;
            head.y = 4.2F;
            body.y = 3.2F;
            leftArm.y = 5.2F;
            rightArm.y = 5.2F;
        } else {
            body.xRot = 0.0F;
            rightLeg.z = 0.0F;
            leftLeg.z = 0.0F;
            rightLeg.y = 12.0F;
            leftLeg.y = 12.0F;
            head.y = 0.0F;
            body.y = 0.0F;
            leftArm.y = 2.0F;
            rightArm.y = 2.0F;
        }

        if (rightArmPose != ArmPose.SPYGLASS) {
            bobModelPart(rightArm, ageInTicks, 1.0F);
        }
        if (leftArmPose != ArmPose.SPYGLASS) {
            bobModelPart(leftArm, ageInTicks, -1.0F);
        }

        if (swimAmount > 0.0F) {
            applySwimPose(player, head, rightArm, leftArm, rightLeg, leftLeg, swimAmount, limbSwing, ageInTicks);
        }

        applyTaczPose(player, head, body, rightArm, leftArm);

        EnumMap<VoxelBodyPart, PartTransform> parts = new EnumMap<>(VoxelBodyPart.class);
        parts.put(VoxelBodyPart.HEAD, PartTransform.create(VoxelBodyPart.HEAD, head, player.yBodyRot));
        parts.put(VoxelBodyPart.BODY, PartTransform.create(VoxelBodyPart.BODY, body, player.yBodyRot));
        parts.put(VoxelBodyPart.RIGHT_ARM, PartTransform.create(VoxelBodyPart.RIGHT_ARM, rightArm, player.yBodyRot));
        parts.put(VoxelBodyPart.LEFT_ARM, PartTransform.create(VoxelBodyPart.LEFT_ARM, leftArm, player.yBodyRot));
        parts.put(VoxelBodyPart.RIGHT_LEG, PartTransform.create(VoxelBodyPart.RIGHT_LEG, rightLeg, player.yBodyRot));
        parts.put(VoxelBodyPart.LEFT_LEG, PartTransform.create(VoxelBodyPart.LEFT_LEG, leftLeg, player.yBodyRot));
        return new BodyPose(parts, player.yBodyRot);
    }

    public static BodyPose capture(VoxelPoseSnapshot snapshot) {
        EnumMap<VoxelBodyPart, PartTransform> parts = new EnumMap<>(VoxelBodyPart.class);
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            VoxelPoseSnapshot.PartData partData = snapshot.part(part);
            if (partData == null) {
                continue;
            }
            parts.put(part, PartTransform.createExact(part, new Matrix4f().set(partData.matrixCopy())));
        }
        return new BodyPose(parts, snapshot.bodyYawDegrees());
    }

    private static void applyAttackPose(Player player, PartState head, PartState body, PartState rightArm, PartState leftArm) {
        float attackTime = player.getAttackAnim(1.0F);
        if (attackTime <= 0.0F) {
            return;
        }

        HumanoidArm attackArmSide = player.swingingArm == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        PartState attackArm = attackArmSide == HumanoidArm.RIGHT ? rightArm : leftArm;
        body.yRot = Mth.sin(Mth.sqrt(attackTime) * (Mth.PI * 2.0F)) * 0.2F;
        if (attackArmSide == HumanoidArm.LEFT) {
            body.yRot *= -1.0F;
        }

        rightArm.z = Mth.sin(body.yRot) * 5.0F;
        rightArm.x = -Mth.cos(body.yRot) * 5.0F;
        leftArm.z = -Mth.sin(body.yRot) * 5.0F;
        leftArm.x = Mth.cos(body.yRot) * 5.0F;
        rightArm.yRot += body.yRot;
        leftArm.yRot += body.yRot;
        leftArm.xRot += body.yRot;

        float t = 1.0F - attackTime;
        t *= t;
        t *= t;
        t = 1.0F - t;
        float sine = Mth.sin(t * Mth.PI);
        float headFollow = Mth.sin(attackTime * Mth.PI) * -(head.xRot - 0.7F) * 0.75F;
        attackArm.xRot -= sine * 1.2F + headFollow;
        attackArm.yRot += body.yRot * 2.0F;
        attackArm.zRot += Mth.sin(attackTime * Mth.PI) * -0.4F;
    }

    private static ArmPose getArmPose(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).isEmpty()) {
            return ArmPose.EMPTY;
        }

        if (player.getUsedItemHand() == hand && player.getUseItemRemainingTicks() > 0) {
            UseAnim useAnim = player.getUseItem().getUseAnimation();
            return switch (useAnim) {
                case BLOCK -> ArmPose.BLOCK;
                case BOW -> ArmPose.BOW_AND_ARROW;
                case SPEAR -> ArmPose.THROW_SPEAR;
                case CROSSBOW -> hand == player.getUsedItemHand() ? ArmPose.CROSSBOW_CHARGE : ArmPose.ITEM;
                case SPYGLASS -> ArmPose.SPYGLASS;
                case TOOT_HORN -> ArmPose.TOOT_HORN;
                case BRUSH -> ArmPose.BRUSH;
                default -> ArmPose.ITEM;
            };
        }

        if (!player.swinging && player.getItemInHand(hand).is(Items.CROSSBOW) && CrossbowItem.isCharged(player.getItemInHand(hand))) {
            return ArmPose.CROSSBOW_HOLD;
        }

        return ArmPose.ITEM;
    }

    private static void poseRightArm(Player player, PartState head, PartState rightArm, PartState leftArm, ArmPose pose) {
        switch (pose) {
            case EMPTY -> rightArm.yRot = 0.0F;
            case BLOCK -> {
                rightArm.xRot = rightArm.xRot * 0.5F - 0.9424779F;
                rightArm.yRot = -(Mth.PI / 6.0F);
            }
            case ITEM -> {
                rightArm.xRot = rightArm.xRot * 0.5F - (Mth.PI / 10.0F);
                rightArm.yRot = 0.0F;
            }
            case THROW_SPEAR -> {
                rightArm.xRot = rightArm.xRot * 0.5F - Mth.PI;
                rightArm.yRot = 0.0F;
            }
            case BOW_AND_ARROW -> {
                rightArm.yRot = -0.1F + head.yRot;
                leftArm.yRot = 0.1F + head.yRot + 0.4F;
                rightArm.xRot = -Mth.PI / 2.0F + head.xRot;
                leftArm.xRot = -Mth.PI / 2.0F + head.xRot;
            }
            case CROSSBOW_CHARGE -> animateCrossbowCharge(rightArm, leftArm, player, true);
            case CROSSBOW_HOLD -> animateCrossbowHold(rightArm, leftArm, head, true);
            case BRUSH -> {
                rightArm.xRot = rightArm.xRot * 0.5F - (Mth.PI / 5.0F);
                rightArm.yRot = 0.0F;
            }
            case SPYGLASS -> {
                rightArm.xRot = Mth.clamp(head.xRot - 1.9198622F - (player.isCrouching() ? 0.2617994F : 0.0F), -2.4F, 3.3F);
                rightArm.yRot = head.yRot - 0.2617994F;
            }
            case TOOT_HORN -> {
                rightArm.xRot = Mth.clamp(head.xRot, -1.2F, 1.2F) - 1.4835298F;
                rightArm.yRot = head.yRot - Mth.PI / 6.0F;
            }
        }
    }

    private static void poseLeftArm(Player player, PartState head, PartState rightArm, PartState leftArm, ArmPose pose) {
        switch (pose) {
            case EMPTY -> leftArm.yRot = 0.0F;
            case BLOCK -> {
                leftArm.xRot = leftArm.xRot * 0.5F - 0.9424779F;
                leftArm.yRot = Mth.PI / 6.0F;
            }
            case ITEM -> {
                leftArm.xRot = leftArm.xRot * 0.5F - Mth.PI / 10.0F;
                leftArm.yRot = 0.0F;
            }
            case THROW_SPEAR -> {
                leftArm.xRot = leftArm.xRot * 0.5F - Mth.PI;
                leftArm.yRot = 0.0F;
            }
            case BOW_AND_ARROW -> {
                rightArm.yRot = -0.1F + head.yRot - 0.4F;
                leftArm.yRot = 0.1F + head.yRot;
                rightArm.xRot = -Mth.PI / 2.0F + head.xRot;
                leftArm.xRot = -Mth.PI / 2.0F + head.xRot;
            }
            case CROSSBOW_CHARGE -> animateCrossbowCharge(rightArm, leftArm, player, false);
            case CROSSBOW_HOLD -> animateCrossbowHold(rightArm, leftArm, head, false);
            case BRUSH -> {
                leftArm.xRot = leftArm.xRot * 0.5F - Mth.PI / 5.0F;
                leftArm.yRot = 0.0F;
            }
            case SPYGLASS -> {
                leftArm.xRot = Mth.clamp(head.xRot - 1.9198622F - (player.isCrouching() ? 0.2617994F : 0.0F), -2.4F, 3.3F);
                leftArm.yRot = head.yRot + 0.2617994F;
            }
            case TOOT_HORN -> {
                leftArm.xRot = Mth.clamp(head.xRot, -1.2F, 1.2F) - 1.4835298F;
                leftArm.yRot = head.yRot + Mth.PI / 6.0F;
            }
        }
    }

    private static void applySwimPose(
            Player player,
            PartState head,
            PartState rightArm,
            PartState leftArm,
            PartState rightLeg,
            PartState leftLeg,
            float swimAmount,
            float limbSwing,
            float ageInTicks
    ) {
        float phase = limbSwing % 26.0F;
        HumanoidArm attackArm = getAttackArm(player);
        float rightSwim = attackArm == HumanoidArm.RIGHT && player.getAttackAnim(1.0F) > 0.0F ? 0.0F : swimAmount;
        float leftSwim = attackArm == HumanoidArm.LEFT && player.getAttackAnim(1.0F) > 0.0F ? 0.0F : swimAmount;

        if (!player.isUsingItem()) {
            if (phase < 14.0F) {
                leftArm.xRot = rotlerpRad(leftSwim, leftArm.xRot, 0.0F);
                rightArm.xRot = Mth.lerp(rightSwim, rightArm.xRot, 0.0F);
                leftArm.yRot = rotlerpRad(leftSwim, leftArm.yRot, Mth.PI);
                rightArm.yRot = Mth.lerp(rightSwim, rightArm.yRot, Mth.PI);
                leftArm.zRot = rotlerpRad(leftSwim, leftArm.zRot, Mth.PI + 1.8707964F * quadraticArmUpdate(phase) / quadraticArmUpdate(14.0F));
                rightArm.zRot = Mth.lerp(rightSwim, rightArm.zRot, Mth.PI - 1.8707964F * quadraticArmUpdate(phase) / quadraticArmUpdate(14.0F));
            } else if (phase < 22.0F) {
                float swing = (phase - 14.0F) / 8.0F;
                leftArm.xRot = rotlerpRad(leftSwim, leftArm.xRot, Mth.PI / 2.0F * swing);
                rightArm.xRot = Mth.lerp(rightSwim, rightArm.xRot, Mth.PI / 2.0F * swing);
                leftArm.yRot = rotlerpRad(leftSwim, leftArm.yRot, Mth.PI);
                rightArm.yRot = Mth.lerp(rightSwim, rightArm.yRot, Mth.PI);
                leftArm.zRot = rotlerpRad(leftSwim, leftArm.zRot, 5.012389F - 1.8707964F * swing);
                rightArm.zRot = Mth.lerp(rightSwim, rightArm.zRot, 1.2707963F + 1.8707964F * swing);
            } else if (phase < 26.0F) {
                float swing = (phase - 22.0F) / 4.0F;
                leftArm.xRot = rotlerpRad(leftSwim, leftArm.xRot, Mth.PI / 2.0F - Mth.PI / 2.0F * swing);
                rightArm.xRot = Mth.lerp(rightSwim, rightArm.xRot, Mth.PI / 2.0F - Mth.PI / 2.0F * swing);
                leftArm.yRot = rotlerpRad(leftSwim, leftArm.yRot, Mth.PI);
                rightArm.yRot = Mth.lerp(rightSwim, rightArm.yRot, Mth.PI);
                leftArm.zRot = rotlerpRad(leftSwim, leftArm.zRot, Mth.PI);
                rightArm.zRot = Mth.lerp(rightSwim, rightArm.zRot, Mth.PI);
            }
        }

        leftLeg.xRot = Mth.lerp(swimAmount, leftLeg.xRot, 0.3F * Mth.cos(limbSwing * 0.33333334F + Mth.PI));
        rightLeg.xRot = Mth.lerp(swimAmount, rightLeg.xRot, 0.3F * Mth.cos(limbSwing * 0.33333334F));
    }

    private static void animateCrossbowHold(PartState rightArm, PartState leftArm, PartState head, boolean rightHanded) {
        PartState primary = rightHanded ? rightArm : leftArm;
        PartState secondary = rightHanded ? leftArm : rightArm;
        primary.yRot = (rightHanded ? -0.3F : 0.3F) + head.yRot;
        secondary.yRot = (rightHanded ? 0.6F : -0.6F) + head.yRot;
        primary.xRot = -Mth.PI / 2.0F + head.xRot + 0.1F;
        secondary.xRot = -1.5F + head.xRot;
    }

    private static void animateCrossbowCharge(PartState rightArm, PartState leftArm, Player player, boolean rightHanded) {
        PartState primary = rightHanded ? rightArm : leftArm;
        PartState secondary = rightHanded ? leftArm : rightArm;
        primary.yRot = rightHanded ? -0.8F : 0.8F;
        primary.xRot = -0.97079635F;
        secondary.xRot = primary.xRot;
        float charge = CrossbowItem.getChargeDuration(player.getUseItem());
        float usingTicks = Mth.clamp(player.getTicksUsingItem(), 0.0F, charge);
        float progress = charge <= 0.0F ? 0.0F : usingTicks / charge;
        secondary.yRot = Mth.lerp(progress, 0.4F, 0.85F) * (rightHanded ? 1.0F : -1.0F);
        secondary.xRot = Mth.lerp(progress, secondary.xRot, -Mth.PI / 2.0F);
    }

    private static void bobModelPart(PartState part, float ageInTicks, float direction) {
        part.zRot += direction * (Mth.cos(ageInTicks * 0.09F) * 0.05F + 0.05F);
        part.xRot += direction * Mth.sin(ageInTicks * 0.067F) * 0.05F;
    }

    private static float rotlerpRad(float amount, float from, float to) {
        float delta = (to - from) % (Mth.PI * 2.0F);
        if (delta < -Mth.PI) {
            delta += Mth.PI * 2.0F;
        }
        if (delta >= Mth.PI) {
            delta -= Mth.PI * 2.0F;
        }
        return from + amount * delta;
    }

    private static float quadraticArmUpdate(float value) {
        return -65.0F * value + value * value;
    }

    private static HumanoidArm getAttackArm(Player player) {
        HumanoidArm mainArm = player.getMainArm();
        return player.swingingArm == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite();
    }

    private static void applyTaczPose(Player player, PartState head, PartState body, PartState rightArm, PartState leftArm) {
        if (!TaczCompat.isMainHandGun(player)) {
            return;
        }

        float aimProgress = Mth.clamp(TaczCompat.getSynAimingProgress(player), 0.0F, 1.0F);
        if (aimProgress <= 0.0F) {
            rightArm.yRot = -0.3F + head.yRot;
            leftArm.yRot = 0.8F + head.yRot;
            rightArm.xRot = -1.4F + head.xRot;
            leftArm.xRot = -1.4F + head.xRot;
        } else {
            float yawLerp = Mth.lerp(aimProgress, 0.3F, 0.35F);
            float pitchLerp = Mth.lerp(aimProgress, 1.4F, 1.6F);
            rightArm.yRot = -yawLerp + head.yRot;
            leftArm.yRot = 0.8F + head.yRot;
            rightArm.xRot = -pitchLerp + head.xRot;
            leftArm.xRot = -pitchLerp + head.xRot;
        }
        body.yRot = 0.0F;
    }

    private enum ArmPose {
        EMPTY(false),
        ITEM(false),
        BLOCK(false),
        BOW_AND_ARROW(true),
        THROW_SPEAR(false),
        CROSSBOW_CHARGE(true),
        CROSSBOW_HOLD(true),
        SPYGLASS(false),
        TOOT_HORN(false),
        BRUSH(false);

        private final boolean twoHanded;

        ArmPose(boolean twoHanded) {
            this.twoHanded = twoHanded;
        }
    }

    public record BodyPose(Map<VoxelBodyPart, PartTransform> parts, float bodyYawDegrees) {
        public PartTransform part(VoxelBodyPart bodyPart) {
            return parts.get(bodyPart);
        }
    }

    public static final class PartTransform {
        private static final float PIXELS_TO_WORLD = 1.0F / 16.0F;
        private final Matrix4f partFromBodyLocal;
        private final AABB bodyLocalBounds;
        private final Matrix4f partWorldFromPlayerLocal;
        private final AABB playerLocalBounds;
        private final boolean exact;

        private PartTransform(
                Matrix4f partFromBodyLocal,
                AABB bodyLocalBounds,
                Matrix4f partWorldFromPlayerLocal,
                AABB playerLocalBounds,
                boolean exact
        ) {
            this.partFromBodyLocal = partFromBodyLocal;
            this.bodyLocalBounds = bodyLocalBounds;
            this.partWorldFromPlayerLocal = partWorldFromPlayerLocal;
            this.playerLocalBounds = playerLocalBounds;
            this.exact = exact;
        }

        public static PartTransform create(VoxelBodyPart part, PartState state, float bodyYaw) {
            Matrix4f bodyLocalFromPart = new Matrix4f()
                    .translate(0.0F, MODEL_FEET_Y * MODEL_TO_WORLD_SCALE, 0.0F)
                    .scale(MODEL_TO_WORLD_SCALE, -MODEL_TO_WORLD_SCALE, MODEL_TO_WORLD_SCALE)
                    .translate(state.x, state.y, state.z)
                    .rotateZYX(state.zRot, state.yRot, state.xRot);
            Matrix4f partFromBodyLocal = new Matrix4f(bodyLocalFromPart).invert();
            AABB bodyLocalBounds = computeBodyLocalBounds(part, bodyLocalFromPart);
            return new PartTransform(partFromBodyLocal, bodyLocalBounds, null, null, false);
        }

        public static PartTransform createExact(VoxelBodyPart part, Matrix4f playerLocalFromPartWorld) {
            Matrix4f partWorldFromPlayerLocal = new Matrix4f(playerLocalFromPartWorld).invert();
            AABB playerLocalBounds = computePlayerLocalBounds(part, playerLocalFromPartWorld);
            return new PartTransform(null, null, partWorldFromPlayerLocal, playerLocalBounds, true);
        }

        public AABB worldBounds(Vec3 basePosition, float bodyYaw) {
            if (exact) {
                return moveBounds(playerLocalBounds, basePosition);
            }

            float yaw = bodyYaw * Mth.DEG_TO_RAD;
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            double minX = Double.POSITIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            double maxZ = Double.NEGATIVE_INFINITY;

            double[] xs = {bodyLocalBounds.minX, bodyLocalBounds.maxX};
            double[] ys = {bodyLocalBounds.minY, bodyLocalBounds.maxY};
            double[] zs = {bodyLocalBounds.minZ, bodyLocalBounds.maxZ};
            for (double x : xs) {
                for (double y : ys) {
                    for (double z : zs) {
                        double worldX = x * cos + z * sin;
                        double worldZ = x * sin - z * cos;
                        double px = basePosition.x + worldX;
                        double py = basePosition.y + y;
                        double pz = basePosition.z + worldZ;
                        minX = Math.min(minX, px);
                        minY = Math.min(minY, py);
                        minZ = Math.min(minZ, pz);
                        maxX = Math.max(maxX, px);
                        maxY = Math.max(maxY, py);
                        maxZ = Math.max(maxZ, pz);
                    }
                }
            }
            return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        }

        public HitboxTraceResult traceHitbox(VoxelBodyPart part, Vec3 worldStart, Vec3 worldEnd, Vec3 basePosition, float bodyYaw) {
            Vector3f start = exact ? toPartLocalExact(worldStart, basePosition) : toPartLocal(worldStart, basePosition, bodyYaw);
            Vector3f end = exact ? toPartLocalExact(worldEnd, basePosition) : toPartLocal(worldEnd, basePosition, bodyYaw);
            return traceHitboxInternal(part, worldStart, worldEnd, start, end);
        }

        public RayTraceResult trace(VoxelBodyPart part, VoxelDamageState state, Vec3 worldStart, Vec3 worldEnd, Vec3 basePosition, float bodyYaw) {
            Vector3f start = exact ? toPartLocalExact(worldStart, basePosition) : toPartLocal(worldStart, basePosition, bodyYaw);
            Vector3f end = exact ? toPartLocalExact(worldEnd, basePosition) : toPartLocal(worldEnd, basePosition, bodyYaw);
            return tracePixels(part, state, worldStart, worldEnd, start, end);
        }

        public Vec3 resolveHit(VoxelBodyPart part, Vec3 worldHitPos, Vec3 basePosition, float bodyYaw) {
            Vector3f partLocal = exact ? toPartLocalExact(worldHitPos, basePosition) : toPartLocal(worldHitPos, basePosition, bodyYaw);
            return new Vec3(
                    clampVoxel(partLocal.x - part.renderMinX(), part.sizeX()),
                    clampVoxel(partLocal.y - part.renderMinY(), part.sizeY()),
                    clampVoxel(partLocal.z - part.renderMinZ(), part.sizeZ())
            );
        }

        public HitboxPointMetrics hitboxMetrics(VoxelBodyPart part, Vec3 worldPos, Vec3 basePosition, float bodyYaw) {
            Vector3f partLocal = exact ? toPartLocalExact(worldPos, basePosition) : toPartLocal(worldPos, basePosition, bodyYaw);
            double minX = part.renderMinX();
            double minY = part.renderMinY();
            double minZ = part.renderMinZ();
            double maxX = minX + part.sizeX();
            double maxY = minY + part.sizeY();
            double maxZ = minZ + part.sizeZ();
            boolean inside = partLocal.x >= minX && partLocal.x <= maxX
                    && partLocal.y >= minY && partLocal.y <= maxY
                    && partLocal.z >= minZ && partLocal.z <= maxZ;
            double dx = distanceToAxis(partLocal.x, minX, maxX);
            double dy = distanceToAxis(partLocal.y, minY, maxY);
            double dz = distanceToAxis(partLocal.z, minZ, maxZ);
            return new HitboxPointMetrics(inside, dx * dx + dy * dy + dz * dz);
        }

        private RayTraceResult tracePixels(
                VoxelBodyPart part,
                VoxelDamageState state,
                Vec3 worldStart,
                Vec3 worldEnd,
                Vector3f start,
                Vector3f end
        ) {
            double dirX = end.x - start.x;
            double dirY = end.y - start.y;
            double dirZ = end.z - start.z;
            HitboxTraceResult hitboxTrace = traceHitboxInternal(part, worldStart, worldEnd, start, end);
            if (hitboxTrace == null) {
                return null;
            }

            double startGridX = start.x - part.renderMinX();
            double startGridY = start.y - part.renderMinY();
            double startGridZ = start.z - part.renderMinZ();
            double dirGridX = dirX;
            double dirGridY = dirY;
            double dirGridZ = dirZ;
            double currentEnterT = hitboxTrace.enterT();
            double currentExitT = hitboxTrace.exitT();
            double sampleT = Math.min(currentExitT, currentEnterT + 1.0E-5D);

            int voxelX = gridIndex(startGridX + dirGridX * sampleT, part.sizeX());
            int voxelY = gridIndex(startGridY + dirGridY * sampleT, part.sizeY());
            int voxelZ = gridIndex(startGridZ + dirGridZ * sampleT, part.sizeZ());
            int stepX = stepDirection(dirGridX);
            int stepY = stepDirection(dirGridY);
            int stepZ = stepDirection(dirGridZ);
            double nextBoundaryTAlongX = nextBoundaryT(startGridX, dirGridX, voxelX, stepX, sampleT);
            double nextBoundaryTAlongY = nextBoundaryT(startGridY, dirGridY, voxelY, stepY, sampleT);
            double nextBoundaryTAlongZ = nextBoundaryT(startGridZ, dirGridZ, voxelZ, stepZ, sampleT);
            double tDeltaX = gridDelta(dirGridX);
            double tDeltaY = gridDelta(dirGridY);
            double tDeltaZ = gridDelta(dirGridZ);

            double inwardX = hitboxTrace.stepX();
            double inwardY = hitboxTrace.stepY();
            double inwardZ = hitboxTrace.stepZ();
            double epsilon = 0.001D;
            double tieEpsilon = 1.0E-7D;

            while (isInsideGrid(voxelX, voxelY, voxelZ, part) && currentEnterT <= currentExitT + tieEpsilon) {
                int index = part.index(voxelX, voxelY, voxelZ);
                VoxelHitResolver.HitMaterial material = state.materialAt(part, index);
                if (material != VoxelHitResolver.HitMaterial.EMPTY) {
                    double hitGridX = startGridX + dirGridX * currentEnterT;
                    double hitGridY = startGridY + dirGridY * currentEnterT;
                    double hitGridZ = startGridZ + dirGridZ * currentEnterT;
                    double hitT = Mth.clamp(currentEnterT, 0.0D, 1.0D);
                    Vec3 worldHitPos = worldStart.lerp(worldEnd, hitT);
                    return new RayTraceResult(
                            worldHitPos,
                            clampVoxel(hitGridX + inwardX * epsilon, part.sizeX()),
                            clampVoxel(hitGridY + inwardY * epsilon, part.sizeY()),
                            clampVoxel(hitGridZ + inwardZ * epsilon, part.sizeZ()),
                            inwardX,
                            inwardY,
                            inwardZ,
                            worldHitPos.distanceToSqr(worldStart),
                            material
                    );
                }

                double nextT = Math.min(nextBoundaryTAlongX, Math.min(nextBoundaryTAlongY, nextBoundaryTAlongZ));
                if (Double.isInfinite(nextT) || nextT > currentExitT + tieEpsilon) {
                    break;
                }

                double enterX = 0.0D;
                double enterY = 0.0D;
                double enterZ = 0.0D;
                if (nextBoundaryTAlongX <= nextT + tieEpsilon) {
                    voxelX += stepX;
                    nextBoundaryTAlongX += tDeltaX;
                    enterX = stepX;
                }
                if (nextBoundaryTAlongY <= nextT + tieEpsilon) {
                    voxelY += stepY;
                    nextBoundaryTAlongY += tDeltaY;
                    enterY = stepY;
                }
                if (nextBoundaryTAlongZ <= nextT + tieEpsilon) {
                    voxelZ += stepZ;
                    nextBoundaryTAlongZ += tDeltaZ;
                    enterZ = stepZ;
                }
                currentEnterT = nextT;
                inwardX = enterX;
                inwardY = enterY;
                inwardZ = enterZ;
            }

            return null;
        }

        private HitboxTraceResult traceHitboxInternal(
                VoxelBodyPart part,
                Vec3 worldStart,
                Vec3 worldEnd,
                Vector3f start,
                Vector3f end
        ) {
            double dirX = end.x - start.x;
            double dirY = end.y - start.y;
            double dirZ = end.z - start.z;
            double minX = part.renderMinX();
            double minY = part.renderMinY();
            double minZ = part.renderMinZ();
            double maxX = minX + part.sizeX();
            double maxY = minY + part.sizeY();
            double maxZ = minZ + part.sizeZ();

            double tMin = 0.0D;
            double tMax = 1.0D;
            AxisStep step = null;

            AxisStep xStep = clipAxis(start.x, dirX, minX, maxX, 0);
            if (xStep == AxisStep.MISS) {
                return null;
            }
            if (xStep != null && xStep.enterT > tMin) {
                tMin = xStep.enterT;
                step = xStep;
            }
            if (xStep != null) {
                tMax = Math.min(tMax, xStep.exitT);
            }

            AxisStep yStep = clipAxis(start.y, dirY, minY, maxY, 1);
            if (yStep == AxisStep.MISS) {
                return null;
            }
            if (yStep != null && yStep.enterT > tMin) {
                tMin = yStep.enterT;
                step = yStep;
            }
            if (yStep != null) {
                tMax = Math.min(tMax, yStep.exitT);
            }

            AxisStep zStep = clipAxis(start.z, dirZ, minZ, maxZ, 2);
            if (zStep == AxisStep.MISS) {
                return null;
            }
            if (zStep != null && zStep.enterT > tMin) {
                tMin = zStep.enterT;
                step = zStep;
            }
            if (zStep != null) {
                tMax = Math.min(tMax, zStep.exitT);
            }

            if (tMin > tMax || tMax < 0.0D || tMin > 1.0D) {
                return null;
            }

            double currentEnterT = Mth.clamp(tMin, 0.0D, 1.0D);
            double currentExitT = Mth.clamp(tMax, 0.0D, 1.0D);
            double sampleT = Math.min(currentExitT, currentEnterT + 1.0E-5D);
            double inwardX = step != null ? step.inwardX : dominantInward(dirX, dirY, dirZ, 0);
            double inwardY = step != null ? step.inwardY : dominantInward(dirX, dirY, dirZ, 1);
            double inwardZ = step != null ? step.inwardZ : dominantInward(dirX, dirY, dirZ, 2);
            double localHitX = start.x + dirX * sampleT;
            double localHitY = start.y + dirY * sampleT;
            double localHitZ = start.z + dirZ * sampleT;
            Vec3 worldHitPos = worldStart.lerp(worldEnd, currentEnterT);

            return new HitboxTraceResult(
                    worldHitPos,
                    localHitX,
                    localHitY,
                    localHitZ,
                    inwardX,
                    inwardY,
                    inwardZ,
                    worldHitPos.distanceToSqr(worldStart),
                    currentEnterT,
                    currentExitT
            );
        }

        private Vector3f toPartLocal(Vec3 worldPos, Vec3 basePosition, float bodyYaw) {
            Vec3 bodyLocal = toBodyLocal(basePosition, bodyYaw, worldPos);
            Vector3f partLocal = new Vector3f((float) bodyLocal.x, (float) bodyLocal.y, (float) bodyLocal.z);
            partFromBodyLocal.transformPosition(partLocal);
            return partLocal;
        }

        private Vector3f toPartLocalExact(Vec3 worldPos, Vec3 basePosition) {
            Vector3f playerLocal = new Vector3f(
                    (float) (worldPos.x - basePosition.x),
                    (float) (worldPos.y - basePosition.y),
                    (float) (worldPos.z - basePosition.z)
            );
            partWorldFromPlayerLocal.transformPosition(playerLocal);
            return playerLocal.mul(16.0F);
        }

        private static AxisStep clipAxis(double start, double direction, double min, double max, int axis) {
            double epsilon = 1.0E-7D;
            if (Math.abs(direction) < epsilon) {
                return start < min || start > max ? AxisStep.MISS : null;
            }

            double t1 = (min - start) / direction;
            double t2 = (max - start) / direction;
            double enter = Math.min(t1, t2);
            double exit = Math.max(t1, t2);
            if (exit < 0.0D || enter > 1.0D) {
                return AxisStep.MISS;
            }

            double inwardX = 0.0D;
            double inwardY = 0.0D;
            double inwardZ = 0.0D;
            boolean enteringMinFace = t1 <= t2;
            if (axis == 0) {
                inwardX = enteringMinFace ? 1.0D : -1.0D;
            } else if (axis == 1) {
                inwardY = enteringMinFace ? 1.0D : -1.0D;
            } else {
                inwardZ = enteringMinFace ? 1.0D : -1.0D;
            }
            return new AxisStep(enter, exit, inwardX, inwardY, inwardZ);
        }

        private static int gridIndex(double value, int size) {
            return Mth.clamp(Mth.floor(clampVoxel(value, size)), 0, size - 1);
        }

        private static int stepDirection(double direction) {
            if (direction > 1.0E-7D) {
                return 1;
            }
            if (direction < -1.0E-7D) {
                return -1;
            }
            return 0;
        }

        private static double nextBoundaryT(double start, double direction, int voxel, int step, double minT) {
            if (step == 0 || Math.abs(direction) < 1.0E-7D) {
                return Double.POSITIVE_INFINITY;
            }

            double boundary = step > 0 ? voxel + 1.0D : voxel;
            double t = (boundary - start) / direction;
            if (t < minT) {
                t = minT;
            }
            return t;
        }

        private static double gridDelta(double direction) {
            return Math.abs(direction) < 1.0E-7D ? Double.POSITIVE_INFINITY : Math.abs(1.0D / direction);
        }

        private static boolean isInsideGrid(int x, int y, int z, VoxelBodyPart part) {
            return x >= 0 && x < part.sizeX()
                    && y >= 0 && y < part.sizeY()
                    && z >= 0 && z < part.sizeZ();
        }

        private static double dominantInward(double dirX, double dirY, double dirZ, int axis) {
            double absX = Math.abs(dirX);
            double absY = Math.abs(dirY);
            double absZ = Math.abs(dirZ);
            if (absX >= absY && absX >= absZ) {
                return axis == 0 ? Math.signum(dirX) : 0.0D;
            }
            if (absY >= absZ) {
                return axis == 1 ? Math.signum(dirY) : 0.0D;
            }
            return axis == 2 ? Math.signum(dirZ) : 0.0D;
        }

        private static AABB moveBounds(AABB bounds, Vec3 offset) {
            return new AABB(
                    bounds.minX + offset.x,
                    bounds.minY + offset.y,
                    bounds.minZ + offset.z,
                    bounds.maxX + offset.x,
                    bounds.maxY + offset.y,
                    bounds.maxZ + offset.z
            );
        }

        private static AABB computePlayerLocalBounds(VoxelBodyPart part, Matrix4f playerLocalFromPartWorld) {
            float minX = part.renderMinX() * PIXELS_TO_WORLD;
            float minY = part.renderMinY() * PIXELS_TO_WORLD;
            float minZ = part.renderMinZ() * PIXELS_TO_WORLD;
            float maxX = minX + part.sizeX() * PIXELS_TO_WORLD;
            float maxY = minY + part.sizeY() * PIXELS_TO_WORLD;
            float maxZ = minZ + part.sizeZ() * PIXELS_TO_WORLD;
            float[] xs = {minX, maxX};
            float[] ys = {minY, maxY};
            float[] zs = {minZ, maxZ};
            double outMinX = Double.POSITIVE_INFINITY;
            double outMinY = Double.POSITIVE_INFINITY;
            double outMinZ = Double.POSITIVE_INFINITY;
            double outMaxX = Double.NEGATIVE_INFINITY;
            double outMaxY = Double.NEGATIVE_INFINITY;
            double outMaxZ = Double.NEGATIVE_INFINITY;

            for (float x : xs) {
                for (float y : ys) {
                    for (float z : zs) {
                        Vector3f point = new Vector3f(x, y, z);
                        playerLocalFromPartWorld.transformPosition(point);
                        outMinX = Math.min(outMinX, point.x);
                        outMinY = Math.min(outMinY, point.y);
                        outMinZ = Math.min(outMinZ, point.z);
                        outMaxX = Math.max(outMaxX, point.x);
                        outMaxY = Math.max(outMaxY, point.y);
                        outMaxZ = Math.max(outMaxZ, point.z);
                    }
                }
            }
            return new AABB(outMinX, outMinY, outMinZ, outMaxX, outMaxY, outMaxZ);
        }

        private static AABB computeBodyLocalBounds(VoxelBodyPart part, Matrix4f bodyLocalFromPart) {
            float minX = part.renderMinX();
            float minY = part.renderMinY();
            float minZ = part.renderMinZ();
            float maxX = minX + part.sizeX();
            float maxY = minY + part.sizeY();
            float maxZ = minZ + part.sizeZ();
            float[] xs = {minX, maxX};
            float[] ys = {minY, maxY};
            float[] zs = {minZ, maxZ};
            double outMinX = Double.POSITIVE_INFINITY;
            double outMinY = Double.POSITIVE_INFINITY;
            double outMinZ = Double.POSITIVE_INFINITY;
            double outMaxX = Double.NEGATIVE_INFINITY;
            double outMaxY = Double.NEGATIVE_INFINITY;
            double outMaxZ = Double.NEGATIVE_INFINITY;

            for (float x : xs) {
                for (float y : ys) {
                    for (float z : zs) {
                        Vector3f point = new Vector3f(x, y, z);
                        bodyLocalFromPart.transformPosition(point);
                        outMinX = Math.min(outMinX, point.x);
                        outMinY = Math.min(outMinY, point.y);
                        outMinZ = Math.min(outMinZ, point.z);
                        outMaxX = Math.max(outMaxX, point.x);
                        outMaxY = Math.max(outMaxY, point.y);
                        outMaxZ = Math.max(outMaxZ, point.z);
                    }
                }
            }
            return new AABB(outMinX, outMinY, outMinZ, outMaxX, outMaxY, outMaxZ);
        }

        private static double distanceToAxis(double value, double min, double max) {
            if (value < min) {
                return min - value;
            }
            if (value > max) {
                return value - max;
            }
            return 0.0D;
        }
    }

    private static Vec3 toBodyLocal(Player player, Vec3 worldHitPos) {
        return toBodyLocal(player.position(), player.yBodyRot, worldHitPos);
    }

    private static Vec3 toBodyLocal(Vec3 basePosition, float bodyYaw, Vec3 worldHitPos) {
        Vec3 relative = worldHitPos.subtract(basePosition);
        float yaw = bodyYaw * Mth.DEG_TO_RAD;
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double localX = relative.x * cos + relative.z * sin;
        double localZ = relative.x * sin - relative.z * cos;
        return new Vec3(localX, relative.y, localZ);
    }

    private static double clampVoxel(double value, int size) {
        return Math.max(0.0D, Math.min(value, Math.nextDown(size)));
    }

    private static final class PartState {
        private float x;
        private float y;
        private float z;
        private float xRot;
        private float yRot;
        private float zRot;

        private PartState(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private PartState(float x, float y, float z, float xRot, float yRot, float zRot) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.xRot = xRot;
            this.yRot = yRot;
            this.zRot = zRot;
        }
    }

    public record RayTraceResult(
            Vec3 worldHitPos,
            double voxelX,
            double voxelY,
            double voxelZ,
            double stepX,
            double stepY,
            double stepZ,
            double distanceToStart,
            VoxelHitResolver.HitMaterial material
    ) {
    }

    public record HitboxTraceResult(
            Vec3 worldHitPos,
            double localHitX,
            double localHitY,
            double localHitZ,
            double stepX,
            double stepY,
            double stepZ,
            double distanceToStart,
            double enterT,
            double exitT
    ) {
    }

    public record HitboxPointMetrics(boolean inside, double distanceToBoundsSqr) {
    }

    private record AxisStep(double enterT, double exitT, double inwardX, double inwardY, double inwardZ) {
        private static final AxisStep MISS = new AxisStep(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 0.0D, 0.0D, 0.0D);
    }
}
