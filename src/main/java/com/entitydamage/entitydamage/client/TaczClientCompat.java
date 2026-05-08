package com.entitydamage.entitydamage.client;

import com.entitydamage.entitydamage.common.TaczCompat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.Method;

public final class TaczClientCompat {
    private static final Method RENDER_GUNS_METHOD;

    static {
        Method renderGunsMethod = null;
        try {
            Class<?> renderClass = Class.forName("com.tacz.guns.client.renderer.other.HumanoidOffhandRender");
            renderGunsMethod = renderClass.getDeclaredMethod("renderGun", LivingEntity.class, PoseStack.class, MultiBufferSource.class, int.class);
            renderGunsMethod.setAccessible(true);
        } catch (ReflectiveOperationException ignored) {
        }
        RENDER_GUNS_METHOD = renderGunsMethod;
    }

    private TaczClientCompat() {
    }

    public static boolean shouldSkipLeftHandItem(LivingEntity entity) {
        return TaczCompat.isMainHandGun(entity);
    }

    public static void renderThirdPersonExtras(LivingEntity entity, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (RENDER_GUNS_METHOD == null) {
            return;
        }
        try {
            RENDER_GUNS_METHOD.invoke(null, entity, poseStack, bufferSource, packedLight);
        } catch (ReflectiveOperationException ignored) {
        }
    }
}
