package com.entitydamage.entitydamage.mixin.client;

import com.entitydamage.entitydamage.common.PreciseHitboxHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "m_109087_", at = @At("TAIL"), remap = false)
    private void entityDamage$pickPrecisePlayers(float partialTick, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity cameraEntity = minecraft.getCameraEntity();
        if (cameraEntity == null || minecraft.level == null || minecraft.gameMode == null) {
            return;
        }

        double reach = minecraft.gameMode.getPickRange();
        double maxEntityDistance = reach;
        boolean limitedRange = false;
        if (minecraft.gameMode.hasFarPickRange()) {
            reach = 6.0D;
            maxEntityDistance = 6.0D;
        } else if (reach > 3.0D) {
            limitedRange = true;
        }

        Vec3 start = cameraEntity.getEyePosition(partialTick);
        Vec3 view = cameraEntity.getViewVector(1.0F);
        Vec3 end = start.add(view.scale(reach));

        HitResult currentHit = minecraft.hitResult;
        boolean currentPlayerHit = currentHit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Player;
        double bestDistance = currentHit != null ? start.distanceToSqr(currentHit.getLocation()) : maxEntityDistance * maxEntityDistance;
        EntityHitResult precisePlayerHit = PreciseHitboxHelper.findNearestPlayerHit(
                minecraft.level,
                cameraEntity,
                start,
                end,
                entity -> !entity.isSpectator() && entity.isPickable(),
                bestDistance
        );

        if (precisePlayerHit != null) {
            Vec3 preciseHitPos = precisePlayerHit.getLocation();
            double preciseDistance = start.distanceToSqr(preciseHitPos);
            if (limitedRange && preciseDistance > 9.0D) {
                minecraft.hitResult = BlockHitResult.miss(
                        preciseHitPos,
                        Direction.getNearest(view.x, view.y, view.z),
                        BlockPos.containing(preciseHitPos)
                );
                minecraft.crosshairPickEntity = null;
                return;
            }

            if (currentPlayerHit || currentHit == null || preciseDistance < bestDistance) {
                Entity entity = precisePlayerHit.getEntity();
                minecraft.hitResult = precisePlayerHit;
                if (entity instanceof LivingEntity || entity instanceof ItemFrame) {
                    minecraft.crosshairPickEntity = entity;
                }
                return;
            }
        }

    }
}
