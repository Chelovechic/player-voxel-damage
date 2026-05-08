package com.entitydamage.entitydamage.client.render;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.client.ClientVoxelModelManager;
import com.entitydamage.entitydamage.client.TaczClientCompat;
import com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity;
import com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity;
import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelDamageManager;
import com.entitydamage.entitydamage.common.VoxelDamageState;
import com.entitydamage.entitydamage.common.VoxelPoseSnapshot;
import com.entitydamage.entitydamage.common.VoxelSkeletonData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.BitSet;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

public final class VoxelPlayerRenderer {
    private static final ResourceLocation VOXEL_TEXTURE = new ResourceLocation(EntityDamageMod.MODID + ":textures/misc/voxel_white.png");
    private static final float SKIN_ATLAS_SIZE = 64.0F;
    private static final float OUTER_LAYER_EXPANSION = 0.25F;
   
    private static final double MEDIUM_DETAIL_DISTANCE_SQR = 12.0D * 12.0D;
    private static final double LOW_DETAIL_DISTANCE_SQR = 24.0D * 24.0D;

   
    private static final WeakHashMap<VoxelDamageState, SkinGeometryCache[]> SKIN_GEOMETRY_CACHE = new WeakHashMap<>();

    private VoxelPlayerRenderer() {
    }

    public static void render(
            AbstractClientPlayer player,
            PlayerRenderer renderer,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        VoxelDamageState state = VoxelDamageManager.clientState(player.getUUID());
        render(player, renderer, partialTick, poseStack, bufferSource, packedLight, state);
    }

    public static void render(
            AbstractClientPlayer player,
            PlayerRenderer renderer,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            VoxelDamageState state
    ) {
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ModelAnimation animation = prepareModel(model, player, partialTick);
        RenderDetail detail = detailFor(player.position());
        VertexConsumer boneConsumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(VOXEL_TEXTURE));
        VertexConsumer skinConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
        VertexConsumer bloodConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(VOXEL_TEXTURE));
        VertexConsumer lineConsumer = Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderHitBoxes()
                ? bufferSource.getBuffer(RenderType.lines())
                : null;
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0F);

        poseStack.pushPose();
        applyRootTransform(player, partialTick, poseStack, animation.bodyRot, animation.ageInTicks);
        renderPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, model.head, VoxelBodyPart.HEAD,
                state.shell(VoxelBodyPart.HEAD), state.flesh(VoxelBodyPart.HEAD), state.skeleton(VoxelBodyPart.HEAD), state.blood(VoxelBodyPart.HEAD), skinLayers(player, VoxelBodyPart.HEAD), detail, state);
        renderPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, model.body, VoxelBodyPart.BODY,
                state.shell(VoxelBodyPart.BODY), state.flesh(VoxelBodyPart.BODY), state.skeleton(VoxelBodyPart.BODY), state.blood(VoxelBodyPart.BODY), skinLayers(player, VoxelBodyPart.BODY), detail, state);
        renderPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, model.rightArm, VoxelBodyPart.RIGHT_ARM,
                state.shell(VoxelBodyPart.RIGHT_ARM), state.flesh(VoxelBodyPart.RIGHT_ARM), state.skeleton(VoxelBodyPart.RIGHT_ARM), state.blood(VoxelBodyPart.RIGHT_ARM), skinLayers(player, VoxelBodyPart.RIGHT_ARM), detail, state);
        renderPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, model.leftArm, VoxelBodyPart.LEFT_ARM,
                state.shell(VoxelBodyPart.LEFT_ARM), state.flesh(VoxelBodyPart.LEFT_ARM), state.skeleton(VoxelBodyPart.LEFT_ARM), state.blood(VoxelBodyPart.LEFT_ARM), skinLayers(player, VoxelBodyPart.LEFT_ARM), detail, state);
        renderPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, model.rightLeg, VoxelBodyPart.RIGHT_LEG,
                state.shell(VoxelBodyPart.RIGHT_LEG), state.flesh(VoxelBodyPart.RIGHT_LEG), state.skeleton(VoxelBodyPart.RIGHT_LEG), state.blood(VoxelBodyPart.RIGHT_LEG), skinLayers(player, VoxelBodyPart.RIGHT_LEG), detail, state);
        renderPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, model.leftLeg, VoxelBodyPart.LEFT_LEG,
                state.shell(VoxelBodyPart.LEFT_LEG), state.flesh(VoxelBodyPart.LEFT_LEG), state.skeleton(VoxelBodyPart.LEFT_LEG), state.blood(VoxelBodyPart.LEFT_LEG), skinLayers(player, VoxelBodyPart.LEFT_LEG), detail, state);
        renderHeldItems(player, model, poseStack, bufferSource, packedLight);
        TaczClientCompat.renderThirdPersonExtras(player, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    public static void renderRagdoll(
            PlayerRagdollEntity ragdoll,
            float partialTick,
            ResourceLocation skinTexture,
            boolean slim,
            int modelPartMask,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        VoxelPoseSnapshot snapshot = ragdoll.interpolatedPose(partialTick);
        if (snapshot == null) {
            return;
        }
        VoxelDamageState state = VoxelDamageManager.clientState(ragdoll.getUUID());
        RenderDetail detail = detailFor(ragdoll.position());
        VertexConsumer boneConsumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(VOXEL_TEXTURE));
        VertexConsumer skinConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(skinTexture));
        VertexConsumer bloodConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(VOXEL_TEXTURE));
        VertexConsumer lineConsumer = Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderHitBoxes()
                ? bufferSource.getBuffer(RenderType.lines())
                : null;
        int overlay = OverlayTexture.NO_OVERLAY;

        renderVisibleSnapshotPart(ragdoll, poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, slim, modelPartMask, snapshot, state, VoxelBodyPart.HEAD, detail);
        renderVisibleSnapshotPart(ragdoll, poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, slim, modelPartMask, snapshot, state, VoxelBodyPart.BODY, detail);
        renderVisibleSnapshotPart(ragdoll, poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, slim, modelPartMask, snapshot, state, VoxelBodyPart.RIGHT_ARM, detail);
        renderVisibleSnapshotPart(ragdoll, poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, slim, modelPartMask, snapshot, state, VoxelBodyPart.LEFT_ARM, detail);
        renderVisibleSnapshotPart(ragdoll, poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, slim, modelPartMask, snapshot, state, VoxelBodyPart.RIGHT_LEG, detail);
        renderVisibleSnapshotPart(ragdoll, poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, slim, modelPartMask, snapshot, state, VoxelBodyPart.LEFT_LEG, detail);
    }

    public static void renderDetachedBodyPart(
            DetachedBodyPartEntity bodyPart,
            float partialTick,
            ResourceLocation skinTexture,
            boolean slim,
            int modelPartMask,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        VoxelPoseSnapshot snapshot = bodyPart.interpolatedPose(partialTick);
        if (snapshot == null) {
            return;
        }
        VoxelDamageState state = VoxelDamageManager.clientState(bodyPart.getUUID());
        RenderDetail detail = detailFor(bodyPart.position());
        VertexConsumer boneConsumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(VOXEL_TEXTURE));
        VertexConsumer skinConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(skinTexture));
        VertexConsumer bloodConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(VOXEL_TEXTURE));
        VertexConsumer lineConsumer = Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderHitBoxes()
                ? bufferSource.getBuffer(RenderType.lines())
                : null;
        int overlay = OverlayTexture.NO_OVERLAY;
        VoxelBodyPart part = bodyPart.bodyPart();
        renderSnapshotPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay,
                snapshot.part(part), part,
                state.shell(part), state.flesh(part), state.skeleton(part), state.blood(part), skinLayers(slim, modelPartMask, part), detail, state);
    }

    public static VoxelPoseSnapshot captureRenderedPose(
            AbstractClientPlayer player,
            PlayerRenderer renderer,
            float partialTick
    ) {
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ModelAnimation animation = prepareModel(model, player, partialTick);
        PoseStack poseStack = new PoseStack();
        applyRootTransform(player, partialTick, poseStack, animation.bodyRot, animation.ageInTicks);
        VoxelPoseSnapshot.PartData[] parts = new VoxelPoseSnapshot.PartData[VoxelBodyPart.values().length];
        parts[VoxelBodyPart.HEAD.ordinal()] = capturePart(poseStack, model.head);
        parts[VoxelBodyPart.BODY.ordinal()] = capturePart(poseStack, model.body);
        parts[VoxelBodyPart.RIGHT_ARM.ordinal()] = capturePart(poseStack, model.rightArm);
        parts[VoxelBodyPart.LEFT_ARM.ordinal()] = capturePart(poseStack, model.leftArm);
        parts[VoxelBodyPart.RIGHT_LEG.ordinal()] = capturePart(poseStack, model.rightLeg);
        parts[VoxelBodyPart.LEFT_LEG.ordinal()] = capturePart(poseStack, model.leftLeg);
        return new VoxelPoseSnapshot(animation.bodyRot, parts);
    }

    private static void renderPart(
            PoseStack poseStack,
            VertexConsumer boneConsumer,
            VertexConsumer skinConsumer,
            VertexConsumer bloodConsumer,
            VertexConsumer lineConsumer,
            int packedLight,
            int overlay,
            ModelPart modelPart,
            VoxelBodyPart part,
            BitSet shellMask,
            BitSet fleshMask,
            BitSet skeletonMask,
            byte[] bloodMask,
            SkinLayers skinLayers,
            RenderDetail detail,
            VoxelDamageState damageState
    ) {
        poseStack.pushPose();
        modelPart.translateAndRotate(poseStack);
        renderCurrentTransformedPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, part, shellMask, fleshMask, skeletonMask, bloodMask, skinLayers, detail, damageState);
        poseStack.popPose();
    }

    private static void renderSnapshotPart(
            PoseStack poseStack,
            VertexConsumer boneConsumer,
            VertexConsumer skinConsumer,
            VertexConsumer bloodConsumer,
            VertexConsumer lineConsumer,
            int packedLight,
            int overlay,
            VoxelPoseSnapshot.PartData partData,
            VoxelBodyPart part,
            BitSet shellMask,
            BitSet fleshMask,
            BitSet skeletonMask,
            byte[] bloodMask,
            SkinLayers skinLayers,
            RenderDetail detail,
            VoxelDamageState damageState
    ) {
        if (partData == null) {
            return;
        }
        poseStack.pushPose();
        poseStack.mulPoseMatrix(new Matrix4f().set(partData.matrixCopy()));
        renderCurrentTransformedPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay, part, shellMask, fleshMask, skeletonMask, bloodMask, skinLayers, detail, damageState);
        poseStack.popPose();
    }

    private static void renderVisibleSnapshotPart(
            PlayerRagdollEntity ragdoll,
            PoseStack poseStack,
            VertexConsumer boneConsumer,
            VertexConsumer skinConsumer,
            VertexConsumer bloodConsumer,
            VertexConsumer lineConsumer,
            int packedLight,
            int overlay,
            boolean slim,
            int modelPartMask,
            VoxelPoseSnapshot snapshot,
            VoxelDamageState state,
            VoxelBodyPart part,
            RenderDetail detail
    ) {
        if (!ragdoll.isPartVisible(part)) {
            return;
        }
        renderSnapshotPart(poseStack, boneConsumer, skinConsumer, bloodConsumer, lineConsumer, packedLight, overlay,
                snapshot.part(part), part, state.shell(part), state.flesh(part), state.skeleton(part), state.blood(part), skinLayers(slim, modelPartMask, part), detail, state);
    }

    private static void renderCurrentTransformedPart(
            PoseStack poseStack,
            VertexConsumer boneConsumer,
            VertexConsumer skinConsumer,
            VertexConsumer bloodConsumer,
            VertexConsumer lineConsumer,
            int packedLight,
            int overlay,
            VoxelBodyPart part,
            BitSet shellMask,
            BitSet fleshMask,
            BitSet skeletonMask,
            byte[] bloodMask,
            SkinLayers skinLayers,
            RenderDetail detail,
            VoxelDamageState damageState
    ) {
        VoxelSkeletonData skeletonData = ClientVoxelModelManager.modelFor(part);
        if (detail != RenderDetail.LOW && !part.isShellIntact(shellMask)) {
            renderSolidMask(
                    poseStack,
                    boneConsumer,
                    packedLight,
                    overlay,
                    part,
                    fleshMask,
                    (bodyPart, x, y, z, index) -> fleshColor(bodyPart, x, y, z, index, bloodMask),
                    1.0F,
                    0.0F,
                    shellMask,
                    skeletonMask
            );
            renderSolidMask(
                    poseStack,
                    boneConsumer,
                    packedLight,
                    overlay,
                    part,
                    skeletonMask,
                    (bodyPart, x, y, z, index) -> bloodyBoneColor(skeletonData.colorAt(index, VoxelBodyPart.BONE_COLOR), bodyPart, x, y, z, index, bloodMask),
                    1.0F,
                    0.0F,
                    fleshMask
            );
        }
        boolean applyBlood = detail == RenderDetail.HIGH;
        boolean hideBloodVoxels = false;
        renderSkinMaskCached(
                poseStack,
                skinConsumer,
                bloodConsumer,
                packedLight,
                overlay,
                damageState,
                part,
                shellMask,
                bloodMask,
                skinLayers.base(),
                applyBlood,
                hideBloodVoxels,
                1.0F,
                0.0F,
                detail
        );
        if (detail == RenderDetail.HIGH && skinLayers.overlay() != null) {
            renderSkinMaskCached(
                    poseStack,
                    skinConsumer,
                    bloodConsumer,
                    packedLight,
                    overlay,
                    damageState,
                    part,
                    shellMask,
                    bloodMask,
                    skinLayers.overlay(),
                    false,
                    true,
                    1.0F,
                    OUTER_LAYER_EXPANSION,
                    detail
            );
        }
        if (lineConsumer != null && detail != RenderDetail.LOW) {
            renderPartHitbox(poseStack, lineConsumer, part);
        }
    }

    private static VoxelPoseSnapshot.PartData capturePart(PoseStack poseStack, ModelPart modelPart) {
        poseStack.pushPose();
        modelPart.translateAndRotate(poseStack);
        float[] matrix = new float[16];
        new Matrix4f(poseStack.last().pose()).get(matrix);
        poseStack.popPose();
        return new VoxelPoseSnapshot.PartData(matrix);
    }

    private static RenderDetail detailFor(Vec3 entityPos) {
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distanceSqr = cameraPos.distanceToSqr(entityPos);
        if (distanceSqr >= LOW_DETAIL_DISTANCE_SQR) {
            return RenderDetail.LOW;
        }
        if (distanceSqr >= MEDIUM_DETAIL_DISTANCE_SQR) {
            return RenderDetail.MEDIUM;
        }
        return RenderDetail.HIGH;
    }

    private static void renderHeldItems(
            AbstractClientPlayer player,
            PlayerModel<AbstractClientPlayer> model,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        boolean rightMainArm = player.getMainArm() == HumanoidArm.RIGHT;
        ItemStack leftHandItem = rightMainArm ? player.getOffhandItem() : player.getMainHandItem();
        ItemStack rightHandItem = rightMainArm ? player.getMainHandItem() : player.getOffhandItem();
        if (leftHandItem.isEmpty() && rightHandItem.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        if (model.young) {
            poseStack.translate(0.0F, 0.75F, 0.0F);
            poseStack.scale(0.5F, 0.5F, 0.5F);
        }
        renderArmWithItem(player, model, rightHandItem, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, HumanoidArm.RIGHT, poseStack, bufferSource, packedLight);
        renderArmWithItem(player, model, leftHandItem, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, HumanoidArm.LEFT, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    private static void renderArmWithItem(
            AbstractClientPlayer player,
            PlayerModel<AbstractClientPlayer> model,
            ItemStack itemStack,
            ItemDisplayContext displayContext,
            HumanoidArm arm,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        if (itemStack.isEmpty()) {
            return;
        }
        if (arm == HumanoidArm.LEFT && TaczClientCompat.shouldSkipLeftHandItem(player)) {
            return;
        }

        poseStack.pushPose();
        model.translateToHand(arm, poseStack);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        boolean leftArm = arm == HumanoidArm.LEFT;
        poseStack.translate((float) (leftArm ? -1 : 1) / 16.0F, 0.125F, -0.625F);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                .renderItem(player, itemStack, displayContext, leftArm, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    private static void renderSolidMask(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int overlay,
            VoxelBodyPart part,
            BitSet mask,
            MaskColorResolver colorResolver,
            float alpha,
            float expansion,
            BitSet... occluders
    ) {
        for (int x = 0; x < part.sizeX(); x++) {
            for (int y = 0; y < part.sizeY(); y++) {
                for (int z = 0; z < part.sizeZ(); z++) {
                    int index = part.index(x, y, z);
                    if (!mask.get(index)) {
                        continue;
                    }
                    int color = colorResolver.colorAt(part, x, y, z, index);

                    float minX = part.renderMinX() + x;
                    float minY = part.renderMinY() + y;
                    float minZ = part.renderMinZ() + z;
                    float maxX = minX + 1.0F;
                    float maxY = minY + 1.0F;
                    float maxZ = minZ + 1.0F;

                    if (!isOccupied(part, x, y - 1, z, mask, occluders)) {
                        emitSolidFace(poseStack, consumer, packedLight, overlay, color, alpha, minX, minY, minZ, maxX, maxY, maxZ, Face.TOP, 0.62F, expansion);
                    }
                    if (!isOccupied(part, x, y + 1, z, mask, occluders)) {
                        emitSolidFace(poseStack, consumer, packedLight, overlay, color, alpha, minX, minY, minZ, maxX, maxY, maxZ, Face.BOTTOM, 1.00F, expansion);
                    }
                    if (!isOccupied(part, x - 1, y, z, mask, occluders)) {
                        emitSolidFace(poseStack, consumer, packedLight, overlay, color, alpha, minX, minY, minZ, maxX, maxY, maxZ, Face.RIGHT, 0.78F, expansion);
                    }
                    if (!isOccupied(part, x + 1, y, z, mask, occluders)) {
                        emitSolidFace(poseStack, consumer, packedLight, overlay, color, alpha, minX, minY, minZ, maxX, maxY, maxZ, Face.LEFT, 0.84F, expansion);
                    }
                    if (!isOccupied(part, x, y, z - 1, mask, occluders)) {
                        emitSolidFace(poseStack, consumer, packedLight, overlay, color, alpha, minX, minY, minZ, maxX, maxY, maxZ, Face.FRONT, 0.90F, expansion);
                    }
                    if (!isOccupied(part, x, y, z + 1, mask, occluders)) {
                        emitSolidFace(poseStack, consumer, packedLight, overlay, color, alpha, minX, minY, minZ, maxX, maxY, maxZ, Face.BACK, 0.72F, expansion);
                    }
                }
            }
        }
    }

    private static boolean hasNeighbor(BitSet mask, VoxelBodyPart part, int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= part.sizeX() || y >= part.sizeY() || z >= part.sizeZ()) {
            return false;
        }
        return mask.get(part.index(x, y, z));
    }

    private static boolean isOccupied(VoxelBodyPart part, int x, int y, int z, BitSet mask, BitSet... occluders) {
        if (hasNeighbor(mask, part, x, y, z)) {
            return true;
        }
        for (BitSet occluder : occluders) {
            if (occluder != null && hasNeighbor(occluder, part, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    private static int bloodColor(byte shade) {
        return switch (shade) {
            case 1 -> 0x8C171B;
            case 2 -> 0xA3171D;
            case 3 -> 0xBC1C23;
            default -> 0xD4292A;
        };
    }

    private static float bloodAlpha(byte shade) {
        return switch (shade) {
            case 1 -> 0.90F;
            case 2 -> 0.96F;
            case 3 -> 1.00F;
            default -> 0.92F;
        };
    }

    private static int fleshColor(VoxelBodyPart part, int x, int y, int z, int index, byte[] bloodMask) {
        int variant = Math.floorMod(part.ordinal() * 37 + x * 19 + y * 11 + z * 7 + index * 3, 5);
        int baseColor = switch (variant) {
            case 0 -> 0x8A4346;
            case 1 -> 0x94484A;
            case 2 -> 0x7B373B;
            case 3 -> 0xA25355;
            default -> 0x873C41;
        };
        byte bloodShade = sampleBloodShade(part, bloodMask, x, y, z, index);
        if (bloodShade == 0) {
            return baseColor;
        }
        float tint = Mth.clamp(0.34F + bloodShade * 0.11F + variant * 0.03F, 0.38F, 0.80F);
        return mixColor(baseColor, bloodColor(bloodShade), tint);
    }

    private static int bloodyBoneColor(int baseColor, VoxelBodyPart part, int x, int y, int z, int index, byte[] bloodMask) {
        byte bloodShade = sampleBoneBloodShade(part, bloodMask, x, y, z, index);
        int variant = Math.floorMod(part.ordinal() * 31 + x * 13 + y * 7 + z * 17 + index * 5, 4);
        if (bloodShade == 0) {
            return baseColor;
        }
        int coverageSeed = Math.floorMod(part.ordinal() * 67 + x * 19 + y * 23 + z * 11 + index * 5, 100);
        int coverageThreshold = 18 + bloodShade * 8 + variant * 4;
        if (coverageSeed > coverageThreshold) {
            return baseColor;
        }
        return boneBloodColor(bloodShade, variant);
    }

    private static byte sampleBloodShade(VoxelBodyPart part, byte[] bloodMask, int x, int y, int z, int index) {
        if (bloodMask == null || bloodMask.length == 0) {
            return 0;
        }
        byte shade = bloodMask[index];
        shade = maxShade(shade, bloodShadeAt(part, bloodMask, x + 1, y, z));
        shade = maxShade(shade, bloodShadeAt(part, bloodMask, x - 1, y, z));
        shade = maxShade(shade, bloodShadeAt(part, bloodMask, x, y + 1, z));
        shade = maxShade(shade, bloodShadeAt(part, bloodMask, x, y - 1, z));
        shade = maxShade(shade, bloodShadeAt(part, bloodMask, x, y, z + 1));
        shade = maxShade(shade, bloodShadeAt(part, bloodMask, x, y, z - 1));
        return shade;
    }

    private static byte sampleBoneBloodShade(VoxelBodyPart part, byte[] bloodMask, int x, int y, int z, int index) {
        if (bloodMask == null || bloodMask.length == 0) {
            return 0;
        }
        byte direct = bloodMask[index];
        if (direct != 0) {
            return direct;
        }
        byte adjacent = 0;
        adjacent = maxShade(adjacent, bloodShadeAt(part, bloodMask, x + 1, y, z));
        adjacent = maxShade(adjacent, bloodShadeAt(part, bloodMask, x - 1, y, z));
        adjacent = maxShade(adjacent, bloodShadeAt(part, bloodMask, x, y + 1, z));
        adjacent = maxShade(adjacent, bloodShadeAt(part, bloodMask, x, y - 1, z));
        adjacent = maxShade(adjacent, bloodShadeAt(part, bloodMask, x, y, z + 1));
        adjacent = maxShade(adjacent, bloodShadeAt(part, bloodMask, x, y, z - 1));
        if (adjacent == 0) {
            return 0;
        }
        int bleedSeed = Math.floorMod(part.ordinal() * 41 + x * 17 + y * 31 + z * 13 + index * 7, 100);
        int spreadChance = 22 + adjacent * 8;
        return bleedSeed <= spreadChance ? adjacent : 0;
    }

    private static byte bloodShadeAt(VoxelBodyPart part, byte[] bloodMask, int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= part.sizeX() || y >= part.sizeY() || z >= part.sizeZ()) {
            return 0;
        }
        return bloodMask[part.index(x, y, z)];
    }

    private static byte maxShade(byte current, byte candidate) {
        return (byte) Math.max(current & 0xFF, candidate & 0xFF);
    }

    private static int boneBloodColor(byte shade, int variant) {
        return switch (Math.floorMod((shade - 1) + variant, 4)) {
            case 0 -> 0x5A0A0C;
            case 1 -> 0x6C1013;
            case 2 -> 0x7A171A;
            default -> 0x8A2325;
        };
    }

    private static int mixColor(int baseColor, int tintColor, float factor) {
        float clamped = Mth.clamp(factor, 0.0F, 1.0F);
        int baseR = (baseColor >> 16) & 255;
        int baseG = (baseColor >> 8) & 255;
        int baseB = baseColor & 255;
        int tintR = (tintColor >> 16) & 255;
        int tintG = (tintColor >> 8) & 255;
        int tintB = tintColor & 255;
        int r = Mth.floor(baseR + (tintR - baseR) * clamped);
        int g = Mth.floor(baseG + (tintG - baseG) * clamped);
        int b = Mth.floor(baseB + (tintB - baseB) * clamped);
        return (r << 16) | (g << 8) | b;
    }

    private static void emitSkinOrBloodFace(
            PoseStack poseStack,
            VertexConsumer skinConsumer,
            VertexConsumer bloodConsumer,
            int packedLight,
            int overlay,
            float minX,
            float minY,
            float minZ,
            float maxX,
            float maxY,
            float maxZ,
            Face face,
            TextureQuad quad,
            float brightness,
            float alpha,
            float expansion,
            byte bloodShade
    ) {
        if (bloodShade != 0) {
            emitSolidFace(poseStack, bloodConsumer, packedLight, overlay, bloodColor(bloodShade), bloodAlpha(bloodShade),
                    minX, minY, minZ, maxX, maxY, maxZ, face, brightness, expansion);
            return;
        }
        emitTexturedFace(poseStack, skinConsumer, packedLight, overlay, minX, minY, minZ, maxX, maxY, maxZ, face, quad, brightness, alpha, expansion);
    }

    private static void emitSolidFace(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int overlay,
            int color,
            float alpha,
            float minX,
            float minY,
            float minZ,
            float maxX,
            float maxY,
            float maxZ,
            Face face,
            float brightness,
            float expansion
    ) {
        float red = ((color >> 16) & 0xFF) / 255.0F * brightness;
        float green = ((color >> 8) & 0xFF) / 255.0F * brightness;
        float blue = (color & 0xFF) / 255.0F * brightness;
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        FaceVertices vertices = face.vertices(minX, minY, minZ, maxX, maxY, maxZ, expansion);

        putVertex(consumer, pose, normal, vertices.x1(), vertices.y1(), vertices.z1(), red, green, blue, alpha, 0.0F, 0.0F, packedLight, overlay, face.normalX, face.normalY, face.normalZ);
        putVertex(consumer, pose, normal, vertices.x2(), vertices.y2(), vertices.z2(), red, green, blue, alpha, 0.0F, 1.0F, packedLight, overlay, face.normalX, face.normalY, face.normalZ);
        putVertex(consumer, pose, normal, vertices.x3(), vertices.y3(), vertices.z3(), red, green, blue, alpha, 1.0F, 1.0F, packedLight, overlay, face.normalX, face.normalY, face.normalZ);
        putVertex(consumer, pose, normal, vertices.x4(), vertices.y4(), vertices.z4(), red, green, blue, alpha, 1.0F, 0.0F, packedLight, overlay, face.normalX, face.normalY, face.normalZ);
    }

    private static void emitTexturedFace(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int overlay,
            float minX,
            float minY,
            float minZ,
            float maxX,
            float maxY,
            float maxZ,
            Face face,
            TextureQuad quad,
            float brightness,
            float alpha,
            float expansion
    ) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        FaceVertices vertices = face.vertices(minX, minY, minZ, maxX, maxY, maxZ, expansion);

        putVertex(consumer, pose, normal, vertices.x1(), vertices.y1(), vertices.z1(), brightness, brightness, brightness, alpha, quad.u1(), quad.v1(), packedLight, overlay, face.normalX, face.normalY, face.normalZ);
        putVertex(consumer, pose, normal, vertices.x2(), vertices.y2(), vertices.z2(), brightness, brightness, brightness, alpha, quad.u2(), quad.v2(), packedLight, overlay, face.normalX, face.normalY, face.normalZ);
        putVertex(consumer, pose, normal, vertices.x3(), vertices.y3(), vertices.z3(), brightness, brightness, brightness, alpha, quad.u3(), quad.v3(), packedLight, overlay, face.normalX, face.normalY, face.normalZ);
        putVertex(consumer, pose, normal, vertices.x4(), vertices.y4(), vertices.z4(), brightness, brightness, brightness, alpha, quad.u4(), quad.v4(), packedLight, overlay, face.normalX, face.normalY, face.normalZ);
    }

    private static void putVertex(
            VertexConsumer consumer,
            Matrix4f pose,
            Matrix3f normalMatrix,
            float x,
            float y,
            float z,
            float red,
            float green,
            float blue,
            float alpha,
            float u,
            float v,
            int packedLight,
            int overlay,
            float normalX,
            float normalY,
            float normalZ
    ) {
        consumer.vertex(pose, x / 16.0F, y / 16.0F, z / 16.0F)
                .color(red, green, blue, alpha)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(packedLight)
                .normal(normalMatrix, normalX, normalY, normalZ)
                .endVertex();
    }

    private static ModelAnimation prepareModel(PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, float partialTick) {
        if (player.isSpectator()) {
            model.setAllVisible(false);
            model.head.visible = true;
            model.hat.visible = true;
        } else {
            model.setAllVisible(true);
            model.hat.visible = player.isModelPartShown(PlayerModelPart.HAT);
            model.jacket.visible = player.isModelPartShown(PlayerModelPart.JACKET);
            model.leftPants.visible = player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
            model.rightPants.visible = player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
            model.leftSleeve.visible = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
            model.rightSleeve.visible = player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
            model.crouching = player.isCrouching();

            HumanoidModel.ArmPose mainPose = getArmPose(player, InteractionHand.MAIN_HAND);
            HumanoidModel.ArmPose offPose = getArmPose(player, InteractionHand.OFF_HAND);
            if (mainPose.isTwoHanded()) {
                offPose = player.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
            }
            if (player.getMainArm() == HumanoidArm.RIGHT) {
                model.rightArmPose = mainPose;
                model.leftArmPose = offPose;
            } else {
                model.rightArmPose = offPose;
                model.leftArmPose = mainPose;
            }
        }

        model.attackTime = player.getAttackAnim(partialTick);
        model.riding = player.isPassenger();
        model.young = player.isBaby();

        float bodyRot = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float headRot = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
        float netHeadYaw = headRot - bodyRot;

        if (player.isPassenger() && player.getVehicle() instanceof LivingEntity vehicle) {
            bodyRot = Mth.rotLerp(partialTick, vehicle.yBodyRotO, vehicle.yBodyRot);
            netHeadYaw = headRot - bodyRot;
            float wrapped = Mth.wrapDegrees(netHeadYaw);
            wrapped = Mth.clamp(wrapped, -85.0F, 85.0F);
            bodyRot = headRot - wrapped;
            if (wrapped * wrapped > 2500.0F) {
                bodyRot += wrapped * 0.2F;
            }
            netHeadYaw = headRot - bodyRot;
        }

        float headPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
        if (LivingEntityRenderer.isEntityUpsideDown(player)) {
            headPitch *= -1.0F;
            netHeadYaw *= -1.0F;
        }

        float ageInTicks = player.tickCount + partialTick;
        float limbSwingAmount = 0.0F;
        float limbSwing = 0.0F;
        if (!player.isPassenger() && player.isAlive()) {
            limbSwingAmount = player.walkAnimation.speed(partialTick);
            limbSwing = player.walkAnimation.position(partialTick);
            if (player.isBaby()) {
                limbSwing *= 3.0F;
            }
            limbSwingAmount = Math.min(limbSwingAmount, 1.0F);
        }

        model.prepareMobModel(player, limbSwing, limbSwingAmount, partialTick);
        model.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        return new ModelAnimation(bodyRot, ageInTicks);
    }

    private static void applyRootTransform(AbstractClientPlayer player, float partialTick, PoseStack poseStack, float bodyRot, float ageInTicks) {
        if (player.hasPose(Pose.SLEEPING)) {
            Direction direction = player.getBedOrientation();
            if (direction != null) {
                float offset = player.getEyeHeight(Pose.STANDING) - 0.1F;
                poseStack.translate((float) (-direction.getStepX()) * offset, 0.0F, (float) (-direction.getStepZ()) * offset);
            }
        }

        setupRotations(player, poseStack, ageInTicks, bodyRot, partialTick);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
    }

    private static void setupRotations(AbstractClientPlayer player, PoseStack poseStack, float ageInTicks, float bodyRot, float partialTick) {
        float swimAmount = player.getSwimAmount(partialTick);
        if (player.isFallFlying()) {
            baseSetupRotations(player, poseStack, ageInTicks, bodyRot, partialTick);
            float flightTicks = (float) player.getFallFlyingTicks() + partialTick;
            float t = Mth.clamp(flightTicks * flightTicks / 100.0F, 0.0F, 1.0F);
            if (!player.isAutoSpinAttack()) {
                poseStack.mulPose(Axis.XP.rotationDegrees(t * (-90.0F - player.getXRot())));
            }
            Vec3 view = player.getViewVector(partialTick);
            Vec3 motion = player.getDeltaMovementLerped(partialTick);
            double motionHorizontal = motion.horizontalDistanceSqr();
            double viewHorizontal = view.horizontalDistanceSqr();
            if (motionHorizontal > 0.0D && viewHorizontal > 0.0D) {
                double dot = (motion.x * view.x + motion.z * view.z) / Math.sqrt(motionHorizontal * viewHorizontal);
                double cross = motion.x * view.z - motion.z * view.x;
                poseStack.mulPose(Axis.YP.rotation((float) (Math.signum(cross) * Math.acos(dot))));
            }
        } else if (swimAmount > 0.0F) {
            baseSetupRotations(player, poseStack, ageInTicks, bodyRot, partialTick);
            float xRot = player.isInWater() ? -90.0F - player.getXRot() : -90.0F;
            poseStack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(swimAmount, 0.0F, xRot)));
            if (player.isVisuallySwimming()) {
                poseStack.translate(0.0F, -1.0F, 0.3F);
            }
        } else {
            baseSetupRotations(player, poseStack, ageInTicks, bodyRot, partialTick);
        }
    }

    private static void baseSetupRotations(AbstractClientPlayer player, PoseStack poseStack, float ageInTicks, float bodyRot, float partialTick) {
        if (player.isFullyFrozen()) {
            bodyRot += (float) (Math.cos(player.tickCount * 3.25D) * Math.PI * 0.4F);
        }

        if (!player.hasPose(Pose.SLEEPING)) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyRot));
        }

        if (player.isAutoSpinAttack()) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F - player.getXRot()));
            poseStack.mulPose(Axis.YP.rotationDegrees((player.tickCount + partialTick) * -75.0F));
        } else if (player.hasPose(Pose.SLEEPING)) {
            Direction direction = player.getBedOrientation();
            float sleepRot = direction != null ? switch (direction) {
                case SOUTH -> 90.0F;
                case WEST -> 0.0F;
                case NORTH -> 270.0F;
                case EAST -> 180.0F;
                default -> bodyRot;
            } : bodyRot;
            poseStack.mulPose(Axis.YP.rotationDegrees(sleepRot));
            poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(270.0F));
        } else if (LivingEntityRenderer.isEntityUpsideDown(player)) {
            poseStack.translate(0.0F, player.getBbHeight() + 0.1F, 0.0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        }
    }

    private static HumanoidModel.ArmPose getArmPose(AbstractClientPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) {
            return HumanoidModel.ArmPose.EMPTY;
        }
        if (player.getUsedItemHand() == hand && player.getUseItemRemainingTicks() > 0) {
            UseAnim anim = stack.getUseAnimation();
            return switch (anim) {
                case BLOCK -> HumanoidModel.ArmPose.BLOCK;
                case BOW -> HumanoidModel.ArmPose.BOW_AND_ARROW;
                case SPEAR -> HumanoidModel.ArmPose.THROW_SPEAR;
                case CROSSBOW -> hand == player.getUsedItemHand() ? HumanoidModel.ArmPose.CROSSBOW_CHARGE : HumanoidModel.ArmPose.ITEM;
                case SPYGLASS -> HumanoidModel.ArmPose.SPYGLASS;
                case TOOT_HORN -> HumanoidModel.ArmPose.TOOT_HORN;
                case BRUSH -> HumanoidModel.ArmPose.BRUSH;
                default -> HumanoidModel.ArmPose.ITEM;
            };
        }
        if (!player.swinging && stack.is(Items.CROSSBOW) && CrossbowItem.isCharged(stack)) {
            return HumanoidModel.ArmPose.CROSSBOW_HOLD;
        }
        return HumanoidModel.ArmPose.ITEM;
    }

    private static void renderPartHitbox(PoseStack poseStack, VertexConsumer lineConsumer, VoxelBodyPart part) {
        float red = switch (part) {
            case HEAD -> 1.0F;
            case BODY -> 0.92F;
            case RIGHT_ARM -> 1.0F;
            case LEFT_ARM -> 0.25F;
            case RIGHT_LEG, LEFT_LEG -> 0.42F;
        };
        float green = switch (part) {
            case HEAD -> 0.82F;
            case BODY -> 0.92F;
            case RIGHT_ARM -> 0.25F;
            case LEFT_ARM -> 0.65F;
            case RIGHT_LEG, LEFT_LEG -> 1.0F;
        };
        float blue = switch (part) {
            case HEAD -> 0.25F;
            case BODY -> 0.92F;
            case RIGHT_ARM -> 0.25F;
            case LEFT_ARM -> 1.0F;
            case RIGHT_LEG, LEFT_LEG -> 0.42F;
        };

        AABB box = new AABB(
                part.renderMinX() / 16.0F,
                part.renderMinY() / 16.0F,
                part.renderMinZ() / 16.0F,
                (part.renderMinX() + part.sizeX()) / 16.0F,
                (part.renderMinY() + part.sizeY()) / 16.0F,
                (part.renderMinZ() + part.sizeZ()) / 16.0F
        );
        LevelRenderer.renderLineBox(poseStack, lineConsumer, box, red, green, blue, 1.0F);
    }

    private static SkinLayers skinLayers(AbstractClientPlayer player, VoxelBodyPart part) {
        int modelPartMask = 0;
        for (PlayerModelPart modelPart : PlayerModelPart.values()) {
            if (player.isModelPartShown(modelPart)) {
                modelPartMask |= modelPart.getMask();
            }
        }
        return skinLayers("slim".equals(player.getModelName()), modelPartMask, part);
    }

    private static SkinLayers skinLayers(boolean slim, int modelPartMask, VoxelBodyPart part) {
        int armWidth = slim ? 3 : 4;
        return switch (part) {
            case HEAD -> new SkinLayers(new SkinBox(0, 0, 8, 8, 8),
                    hasModelPart(modelPartMask, PlayerModelPart.HAT) ? new SkinBox(32, 0, 8, 8, 8) : null);
            case BODY -> new SkinLayers(new SkinBox(16, 16, 8, 12, 4),
                    hasModelPart(modelPartMask, PlayerModelPart.JACKET) ? new SkinBox(16, 32, 8, 12, 4) : null);
            case RIGHT_ARM -> new SkinLayers(new SkinBox(40, 16, armWidth, 12, 4),
                    hasModelPart(modelPartMask, PlayerModelPart.RIGHT_SLEEVE) ? new SkinBox(40, 32, armWidth, 12, 4) : null);
            case LEFT_ARM -> new SkinLayers(new SkinBox(32, 48, armWidth, 12, 4),
                    hasModelPart(modelPartMask, PlayerModelPart.LEFT_SLEEVE) ? new SkinBox(48, 48, armWidth, 12, 4) : null);
            case RIGHT_LEG -> new SkinLayers(new SkinBox(0, 16, 4, 12, 4),
                    hasModelPart(modelPartMask, PlayerModelPart.RIGHT_PANTS_LEG) ? new SkinBox(0, 32, 4, 12, 4) : null);
            case LEFT_LEG -> new SkinLayers(new SkinBox(16, 48, 4, 12, 4),
                    hasModelPart(modelPartMask, PlayerModelPart.LEFT_PANTS_LEG) ? new SkinBox(0, 48, 4, 12, 4) : null);
        };
    }

    private static boolean hasModelPart(int modelPartMask, PlayerModelPart part) {
        return (modelPartMask & part.getMask()) == part.getMask();
    }

    private static float normalizeTexture(float value) {
        return value / SKIN_ATLAS_SIZE;
    }

    private record SkinLayers(SkinBox base, SkinBox overlay) {
    }

    private record SkinBox(int texU, int texV, int textureWidth, int textureHeight, int textureDepth) {
        TextureQuad top(VoxelBodyPart part, int x, int z) {
            float u0 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + scale(textureWidth, x, part.sizeX()));
            float u1 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + scale(textureWidth, x + 1, part.sizeX()));
            float v0 = VoxelPlayerRenderer.normalizeTexture(texV + scale(textureDepth, part.sizeZ() - z - 1, part.sizeZ()));
            float v1 = VoxelPlayerRenderer.normalizeTexture(texV + scale(textureDepth, part.sizeZ() - z, part.sizeZ()));
            return new TextureQuad(u1, v0, u0, v0, u0, v1, u1, v1);
        }

        TextureQuad bottom(VoxelBodyPart part, int x, int z) {
            float u0 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + textureWidth + scale(textureWidth, x, part.sizeX()));
            float u1 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + textureWidth + scale(textureWidth, x + 1, part.sizeX()));
            float v0 = VoxelPlayerRenderer.normalizeTexture(texV + scale(textureDepth, part.sizeZ() - z - 1, part.sizeZ()));
            float v1 = VoxelPlayerRenderer.normalizeTexture(texV + scale(textureDepth, part.sizeZ() - z, part.sizeZ()));
            return new TextureQuad(u1, v1, u0, v1, u0, v0, u1, v0);
        }

        TextureQuad right(VoxelBodyPart part, int y, int z) {
            float u0 = VoxelPlayerRenderer.normalizeTexture(texU + scale(textureDepth, part.sizeZ() - z - 1, part.sizeZ()));
            float u1 = VoxelPlayerRenderer.normalizeTexture(texU + scale(textureDepth, part.sizeZ() - z, part.sizeZ()));
            float v0 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y, part.sizeY()));
            float v1 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y + 1, part.sizeY()));
            return new TextureQuad(u1, v0, u0, v0, u0, v1, u1, v1);
        }

        TextureQuad left(VoxelBodyPart part, int y, int z) {
            float u0 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + textureWidth + scale(textureDepth, z, part.sizeZ()));
            float u1 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + textureWidth + scale(textureDepth, z + 1, part.sizeZ()));
            float v0 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y, part.sizeY()));
            float v1 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y + 1, part.sizeY()));
            return new TextureQuad(u1, v0, u0, v0, u0, v1, u1, v1);
        }

        TextureQuad front(VoxelBodyPart part, int x, int y) {
            float u0 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + scale(textureWidth, x, part.sizeX()));
            float u1 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + scale(textureWidth, x + 1, part.sizeX()));
            float v0 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y, part.sizeY()));
            float v1 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y + 1, part.sizeY()));
            return new TextureQuad(u1, v0, u0, v0, u0, v1, u1, v1);
        }

        TextureQuad back(VoxelBodyPart part, int x, int y) {
            float u0 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + textureWidth + textureDepth + scale(textureWidth, part.sizeX() - x - 1, part.sizeX()));
            float u1 = VoxelPlayerRenderer.normalizeTexture(texU + textureDepth + textureWidth + textureDepth + scale(textureWidth, part.sizeX() - x, part.sizeX()));
            float v0 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y, part.sizeY()));
            float v1 = VoxelPlayerRenderer.normalizeTexture(texV + textureDepth + scale(textureHeight, y + 1, part.sizeY()));
            return new TextureQuad(u1, v0, u0, v0, u0, v1, u1, v1);
        }

        private static float scale(int textureSize, int position, int renderSize) {
            return textureSize * (position / (float) renderSize);
        }
    }

    private record TextureQuad(float u1, float v1, float u2, float v2, float u3, float v3, float u4, float v4) {
    }

    private record FaceVertices(
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float x4, float y4, float z4
    ) {
    }

    private enum Face {
        TOP(0.0F, -1.0F, 0.0F) {
            @Override
            FaceVertices vertices(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float expansion) {
                float y = minY - expansion;
                return new FaceVertices(maxX, y, maxZ, minX, y, maxZ, minX, y, minZ, maxX, y, minZ);
            }
        },
        BOTTOM(0.0F, 1.0F, 0.0F) {
            @Override
            FaceVertices vertices(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float expansion) {
                float y = maxY + expansion;
                return new FaceVertices(maxX, y, minZ, minX, y, minZ, minX, y, maxZ, maxX, y, maxZ);
            }
        },
        RIGHT(-1.0F, 0.0F, 0.0F) {
            @Override
            FaceVertices vertices(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float expansion) {
                float x = minX - expansion;
                return new FaceVertices(x, minY, minZ, x, minY, maxZ, x, maxY, maxZ, x, maxY, minZ);
            }
        },
        LEFT(1.0F, 0.0F, 0.0F) {
            @Override
            FaceVertices vertices(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float expansion) {
                float x = maxX + expansion;
                return new FaceVertices(x, minY, maxZ, x, minY, minZ, x, maxY, minZ, x, maxY, maxZ);
            }
        },
        FRONT(0.0F, 0.0F, -1.0F) {
            @Override
            FaceVertices vertices(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float expansion) {
                float z = minZ - expansion;
                return new FaceVertices(maxX, minY, z, minX, minY, z, minX, maxY, z, maxX, maxY, z);
            }
        },
        BACK(0.0F, 0.0F, 1.0F) {
            @Override
            FaceVertices vertices(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float expansion) {
                float z = maxZ + expansion;
                return new FaceVertices(minX, minY, z, maxX, minY, z, maxX, maxY, z, minX, maxY, z);
            }
        };

        private final float normalX;
        private final float normalY;
        private final float normalZ;

        Face(float normalX, float normalY, float normalZ) {
            this.normalX = normalX;
            this.normalY = normalY;
            this.normalZ = normalZ;
        }

        abstract FaceVertices vertices(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float expansion);
    }

    private record ModelAnimation(float bodyRot, float ageInTicks) {
    }

    @FunctionalInterface
    private interface MaskColorResolver {
        int colorAt(VoxelBodyPart part, int x, int y, int z, int index);
    }

    private enum RenderDetail {
        HIGH,
        MEDIUM,
        LOW
    }

    private record SkinExposedFace(
            int index,
            int x,
            int y,
            int z,
            Face face
    ) {
    }

    private static final class SkinGeometryCache {
        private int lastShellHash = Integer.MIN_VALUE;
        private List<SkinExposedFace> exposedFaces = List.of();

        private void rebuild(VoxelBodyPart part, BitSet shellMask) {
            this.lastShellHash = shellMask.hashCode();
            this.exposedFaces = computeExposedSkinFaces(part, shellMask);
        }
    }

    private static List<SkinExposedFace> computeExposedSkinFaces(VoxelBodyPart part, BitSet shellMask) {
        ArrayList<SkinExposedFace> faces = new ArrayList<>();
        for (int x = 0; x < part.sizeX(); x++) {
            for (int y = 0; y < part.sizeY(); y++) {
                for (int z = 0; z < part.sizeZ(); z++) {
                    int index = part.index(x, y, z);
                    if (!shellMask.get(index)) {
                        continue;
                    }
                    if (!hasNeighbor(shellMask, part, x, y - 1, z)) {
                        faces.add(new SkinExposedFace(index, x, y, z, Face.TOP));
                    }
                    if (!hasNeighbor(shellMask, part, x, y + 1, z)) {
                        faces.add(new SkinExposedFace(index, x, y, z, Face.BOTTOM));
                    }
                    if (!hasNeighbor(shellMask, part, x - 1, y, z)) {
                        faces.add(new SkinExposedFace(index, x, y, z, Face.RIGHT));
                    }
                    if (!hasNeighbor(shellMask, part, x + 1, y, z)) {
                        faces.add(new SkinExposedFace(index, x, y, z, Face.LEFT));
                    }
                    if (!hasNeighbor(shellMask, part, x, y, z - 1)) {
                        faces.add(new SkinExposedFace(index, x, y, z, Face.FRONT));
                    }
                    if (!hasNeighbor(shellMask, part, x, y, z + 1)) {
                        faces.add(new SkinExposedFace(index, x, y, z, Face.BACK));
                    }
                }
            }
        }
        return faces;
    }

    private static SkinGeometryCache cacheForSkinPart(VoxelDamageState damageState, VoxelBodyPart part) {
        SkinGeometryCache[] caches = SKIN_GEOMETRY_CACHE.get(damageState);
        if (caches == null) {
            caches = new SkinGeometryCache[VoxelBodyPart.values().length];
            SKIN_GEOMETRY_CACHE.put(damageState, caches);
        }
        int idx = part.ordinal();
        SkinGeometryCache cache = caches[idx];
        if (cache == null) {
            cache = new SkinGeometryCache();
            caches[idx] = cache;
        }
        return cache;
    }

    private static boolean shouldSubsampleLowLOD(SkinExposedFace face) {
        // Keep the silhouette but reduce geometry by skipping every other "cell".
        // This is intentionally simple to keep the visual readable from afar.
        return switch (face.face) {
            case TOP, BOTTOM -> (face.x & 1) != 0 || (face.z & 1) != 0;
            case RIGHT, LEFT -> (face.y & 1) != 0 || (face.z & 1) != 0;
            case FRONT, BACK -> (face.x & 1) != 0 || (face.y & 1) != 0;
        };
    }

    private static void renderSkinMaskCached(
            PoseStack poseStack,
            VertexConsumer skinConsumer,
            VertexConsumer bloodConsumer,
            int packedLight,
            int overlay,
            VoxelDamageState damageState,
            VoxelBodyPart part,
            BitSet shellMask,
            byte[] bloodMask,
            SkinBox skinBox,
            boolean applyBlood,
            boolean hideBloodVoxels,
            float alpha,
            float expansion,
            RenderDetail detail
    ) {
        SkinGeometryCache cache = cacheForSkinPart(damageState, part);
        int shellHash = shellMask.hashCode();
        if (cache.lastShellHash != shellHash) {
            cache.rebuild(part, shellMask);
        }

        for (SkinExposedFace face : cache.exposedFaces) {
            if (detail == RenderDetail.LOW && shouldSubsampleLowLOD(face)) {
                continue;
            }
            if (hideBloodVoxels && bloodMask != null && bloodMask[face.index] != 0) {
                continue;
            }

            byte bloodShade = applyBlood && bloodMask != null ? bloodMask[face.index] : 0;

            // UVs are face-dependent.
            TextureQuad quad = switch (face.face) {
                case TOP -> skinBox.top(part, face.x, face.z);
                case BOTTOM -> skinBox.bottom(part, face.x, face.z);
                case RIGHT -> skinBox.right(part, face.y, face.z);
                case LEFT -> skinBox.left(part, face.y, face.z);
                case FRONT -> skinBox.front(part, face.x, face.y);
                case BACK -> skinBox.back(part, face.x, face.y);
            };

            float minX = part.renderMinX() + face.x;
            float minY = part.renderMinY() + face.y;
            float minZ = part.renderMinZ() + face.z;
            float maxX = minX + 1.0F;
            float maxY = minY + 1.0F;
            float maxZ = minZ + 1.0F;

            float brightness = switch (face.face) {
                case TOP -> 0.62F;
                case BOTTOM -> 1.00F;
                case RIGHT -> 0.78F;
                case LEFT -> 0.84F;
                case FRONT -> 0.90F;
                case BACK -> 0.72F;
            };

            emitSkinOrBloodFace(
                    poseStack,
                    skinConsumer,
                    bloodConsumer,
                    packedLight,
                    overlay,
                    minX,
                    minY,
                    minZ,
                    maxX,
                    maxY,
                    maxZ,
                    face.face,
                    quad,
                    brightness,
                    alpha,
                    expansion,
                    bloodShade
            );
        }
    }
}
