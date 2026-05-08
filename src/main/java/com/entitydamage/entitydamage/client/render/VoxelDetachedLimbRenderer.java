package com.entitydamage.entitydamage.client.render;

import com.entitydamage.entitydamage.client.EntityDamageClientConfig;
import com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

public final class VoxelDetachedLimbRenderer extends EntityRenderer<DetachedBodyPartEntity> {
    public VoxelDetachedLimbRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(DetachedBodyPartEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (EntityDamageClientConfig.useMaxRenderDistance()
                && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.position()) > EntityDamageClientConfig.maxRenderDistanceSqr()) {
            return;
        }
        SkinAppearance appearance = resolveAppearance(entity);
        VoxelPlayerRenderer.renderDetachedBodyPart(entity, partialTick, appearance.skinTexture(), appearance.slim(), entity.modelPartsMask() & 0xFF, poseStack, bufferSource, packedLight);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(DetachedBodyPartEntity entity) {
        return resolveAppearance(entity).skinTexture();
    }

    private static SkinAppearance resolveAppearance(DetachedBodyPartEntity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        PlayerInfo playerInfo = minecraft.getConnection() != null ? minecraft.getConnection().getPlayerInfo(entity.playerId()) : null;
        if (playerInfo != null) {
            return new SkinAppearance(playerInfo.getSkinLocation(), "slim".equals(playerInfo.getModelName()));
        }
        return new SkinAppearance(DefaultPlayerSkin.getDefaultSkin(entity.playerId()), "slim".equals(DefaultPlayerSkin.getSkinModelName(entity.playerId())));
    }

    private record SkinAppearance(ResourceLocation skinTexture, boolean slim) {
    }
}
