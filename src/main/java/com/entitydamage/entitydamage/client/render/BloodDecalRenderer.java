package com.entitydamage.entitydamage.client.render;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.common.entity.BloodDecalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class BloodDecalRenderer extends EntityRenderer<BloodDecalEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(EntityDamageMod.MODID, "textures/entity/blood_decal.png");
    private static final double MAX_RENDER_DISTANCE_SQR = 18.0D * 18.0D;

    public BloodDecalRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(BloodDecalEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.position()) > MAX_RENDER_DISTANCE_SQR) {
            return;
        }
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(TEXTURE));
        poseStack.pushPose();
        orientToFace(entity, poseStack);
        poseStack.mulPose(Axis.YP.rotationDegrees(entity.rotationDegrees()));
        float minX = -entity.sizeX();
        float maxX = entity.sizeX();
        float minZ = -entity.sizeZ();
        float maxZ = entity.sizeZ();
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        int color = 0x6A0505;
        float shade = entity.shade();
        float r = ((color >> 16) & 0xFF) / 255.0F * shade;
        float g = ((color >> 8) & 0xFF) / 255.0F * (0.92F + shade * 0.08F);
        float b = (color & 0xFF) / 255.0F * (0.88F + shade * 0.12F);
        emit(consumer, pose, normal, minX, 0.0F, minZ, 0.0F, 1.0F, packedLight, r, g, b, entity.alpha());
        emit(consumer, pose, normal, maxX, 0.0F, minZ, 1.0F, 1.0F, packedLight, r, g, b, entity.alpha());
        emit(consumer, pose, normal, maxX, 0.0F, maxZ, 1.0F, 0.0F, packedLight, r, g, b, entity.alpha());
        emit(consumer, pose, normal, minX, 0.0F, maxZ, 0.0F, 0.0F, packedLight, r, g, b, entity.alpha());
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(BloodDecalEntity entity) {
        return TEXTURE;
    }

    private static void orientToFace(BloodDecalEntity entity, PoseStack poseStack) {
        switch (entity.face()) {
            case DOWN -> {
                poseStack.translate(0.0D, -0.01D, 0.0D);
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            }
            case NORTH -> {
                poseStack.translate(0.0D, 0.0D, -0.01D);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            }
            case SOUTH -> {
                poseStack.translate(0.0D, 0.0D, 0.01D);
                poseStack.mulPose(Axis.XN.rotationDegrees(90.0F));
            }
            case WEST -> {
                poseStack.translate(-0.01D, 0.0D, 0.0D);
                poseStack.mulPose(Axis.ZN.rotationDegrees(90.0F));
            }
            case EAST -> {
                poseStack.translate(0.01D, 0.0D, 0.0D);
                poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F));
            }
            case UP -> poseStack.translate(0.0D, 0.01D, 0.0D);
        }
    }

    private static void emit(VertexConsumer consumer, Matrix4f pose, Matrix3f normal, float x, float y, float z, float u, float v, int light, float r, float g, float b, float a) {
        consumer.vertex(pose, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }
}
