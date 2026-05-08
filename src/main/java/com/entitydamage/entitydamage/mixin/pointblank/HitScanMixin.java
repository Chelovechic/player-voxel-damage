package com.entitydamage.entitydamage.mixin.pointblank;

import com.entitydamage.entitydamage.common.PointBlankCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Predicate;

@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.util.HitScan", remap = false)
public abstract class HitScanMixin {
    @Inject(
            method = "getNearestObjectInCrosshair(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FDLjava/util/function/Predicate;Ljava/util/function/Predicate;Ljava/util/List;)Lnet/minecraft/world/phys/HitResult;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void entityDamage$usePrecisePlayerHitboxes(
            LivingEntity shooter,
            Vec3 startVec,
            Vec3 directionVec,
            float partialTick,
            double distance,
            Predicate<Block> destroyBlockPredicate,
            Predicate<Block> passThroughBlockPredicate,
            List<BlockPos> ignoredBlocks,
            CallbackInfoReturnable<HitResult> cir
    ) {
        cir.setReturnValue(PointBlankCompat.getNearestObjectInCrosshair(
                shooter,
                startVec,
                directionVec,
                distance,
                destroyBlockPredicate,
                passThroughBlockPredicate,
                ignoredBlocks
        ));
    }

    @Inject(
            method = "ensureEntityInCrosshair(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FDF)Lnet/minecraft/world/phys/HitResult;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void entityDamage$removeInflatedEnsureTarget(
            LivingEntity shooter,
            Entity target,
            Vec3 startVec,
            Vec3 directionVec,
            float partialTick,
            double distance,
            float inflate,
            CallbackInfoReturnable<HitResult> cir
    ) {
        cir.setReturnValue(PointBlankCompat.ensureEntityInCrosshair(shooter, target, startVec, directionVec, distance));
    }

    @Inject(
            method = "isHeadshot(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/Vec3;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void entityDamage$usePreciseHeadshotCheck(
            LivingEntity entity,
            Vec3 hitPos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            cir.setReturnValue(PointBlankCompat.isHeadshot(entity, hitPos));
        }
    }
}
