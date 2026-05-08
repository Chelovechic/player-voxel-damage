package com.entitydamage.entitydamage.mixin.vanilla;

import com.entitydamage.entitydamage.common.PreciseHitboxHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilMixin {
    @Inject(method = "m_37287_", at = @At("HEAD"), cancellable = true, remap = false)
    private static void entityDamage$usePrecisePlayerHitboxes(
            Entity source,
            Vec3 start,
            Vec3 end,
            AABB searchBox,
            Predicate<Entity> predicate,
            double maxDistance,
            CallbackInfoReturnable<EntityHitResult> cir
    ) {
        if (!entityDamage$shouldUsePreciseHitboxes(source.level())) {
            return;
        }
        cir.setReturnValue(PreciseHitboxHelper.getEntityHitResult(source.level(), source, start, end, searchBox, predicate, maxDistance, 0.0F, true));
    }

    @Inject(method = "m_150175_", at = @At("HEAD"), cancellable = true, remap = false)
    private static void entityDamage$usePrecisePlayerHitboxes(
            Level level,
            Entity source,
            Vec3 start,
            Vec3 end,
            AABB searchBox,
            Predicate<Entity> predicate,
            float inflate,
            CallbackInfoReturnable<EntityHitResult> cir
    ) {
        if (!entityDamage$shouldUsePreciseHitboxes(level)) {
            return;
        }
        cir.setReturnValue(PreciseHitboxHelper.getEntityHitResult(level, source, start, end, searchBox, predicate, Double.MAX_VALUE, inflate, false));
    }

    private static boolean entityDamage$shouldUsePreciseHitboxes(Level level) {
        for (Player ignored : level.players()) {
            return true;
        }
        return false;
    }
}
