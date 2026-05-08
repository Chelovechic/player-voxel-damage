package com.entitydamage.entitydamage.common;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

public final class PointBlankCompat {
    private PointBlankCompat() {
    }

    public static HitResult getNearestObjectInCrosshair(
            LivingEntity shooter,
            Vec3 startVec,
            Vec3 directionVec,
            double distance,
            Predicate<Block> destroyBlockPredicate,
            Predicate<Block> passThroughBlockPredicate,
            List<BlockPos> ignoredBlocks
    ) {
        Vec3 endVec = startVec.add(directionVec.scale(distance));
        EntityHitResult bestEntityHit = findNearestEntityHit(shooter, startVec, endVec);
        double bestEntityDistance = bestEntityHit != null ? startVec.distanceTo(bestEntityHit.getLocation()) : Double.MAX_VALUE;
        BlockHitResult blockHit = clipBlocks(shooter.level(), shooter, startVec, endVec);

        while (blockHit.getType() != HitResult.Type.MISS) {
            BlockPos blockPos = blockHit.getBlockPos();
            Block block = shooter.level().getBlockState(blockPos).getBlock();
            if (destroyBlockPredicate.test(block)) {
                blockHit = clipBlocks(shooter.level(), shooter, blockHit.getLocation(), endVec);
                continue;
            }
            if (passThroughBlockPredicate.test(block)) {
                ignoredBlocks.add(blockPos);
                blockHit = clipBlocks(shooter.level(), shooter, blockHit.getLocation(), endVec);
                continue;
            }

            double blockDistance = startVec.distanceTo(blockHit.getLocation());
            if (bestEntityHit != null && bestEntityDistance < blockDistance) {
                return bestEntityHit;
            }
            return blockHit;
        }

        return bestEntityHit != null ? bestEntityHit : blockHit;
    }

    public static HitResult ensureEntityInCrosshair(
            LivingEntity shooter,
            Entity target,
            Vec3 startVec,
            Vec3 directionVec,
            double distance
    ) {
        Vec3 endVec = startVec.add(directionVec.scale(distance));
        if (target instanceof Player player) {
            if (!isValidTarget(shooter, player)) {
                return null;
            }
            VoxelHitResolver.ResolvedHit hit = VoxelHitResolver.resolve(player, startVec, endVec);
            if (hit != null) {
                PreciseHitboxHelper.storePendingHit(player, shooter, hit);
                return new EntityHitResult(player, hit.worldHitPos());
            }
            return null;
        }
        if (target instanceof com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity ragdollEntity) {
            if (!isValidTarget(shooter, ragdollEntity)) {
                return null;
            }
            VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(ragdollEntity, shooter, startVec, endVec);
            if (hit != null) {
                PreciseHitboxHelper.storePendingHit(ragdollEntity.getUUID(), shooter, hit, ragdollEntity.level().getGameTime());
                return new EntityHitResult(ragdollEntity, hit.worldHitPos());
            }
            return null;
        }
        if (target instanceof com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity detachedBodyPartEntity) {
            if (!isValidTarget(shooter, detachedBodyPartEntity)) {
                return null;
            }
            VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(detachedBodyPartEntity, shooter, startVec, endVec);
            if (hit != null) {
                PreciseHitboxHelper.storePendingHit(detachedBodyPartEntity.getUUID(), shooter, hit, detachedBodyPartEntity.level().getGameTime());
                return new EntityHitResult(detachedBodyPartEntity, hit.worldHitPos());
            }
            return null;
        }

        if (!isValidTarget(shooter, target)) {
            return null;
        }

        Vec3 hitPos = target.getBoundingBox().clip(startVec, endVec).orElse(null);
        return hitPos != null ? new EntityHitResult(target, hitPos) : null;
    }

    public static boolean isHeadshot(LivingEntity entity, Vec3 hitPos) {
        if (entity instanceof Player player) {
            VoxelHitResolver.ResolvedHit hit = VoxelHitResolver.resolve(player, hitPos);
            return hit != null && hit.part() == VoxelBodyPart.HEAD;
        }
        return false;
    }

    private static EntityHitResult findNearestEntityHit(LivingEntity shooter, Vec3 startVec, Vec3 endVec) {
        Level level = shooter.level();
        AABB searchBox = shooter.getBoundingBox().expandTowards(endVec.subtract(startVec));
        EntityHitResult bestHit = null;
        double bestDistance = Double.MAX_VALUE;

        for (Entity entity : level.getEntities(shooter, searchBox)) {
            if (entity instanceof Player) {
                continue;
            }
            if (!isValidTarget(shooter, entity)) {
                continue;
            }
            if (entity instanceof com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity ragdollEntity) {
                VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(ragdollEntity, shooter, startVec, endVec);
                if (hit == null) {
                    continue;
                }
                double distance = startVec.distanceTo(hit.worldHitPos());
                if (distance < bestDistance) {
                    bestDistance = distance;
                    PreciseHitboxHelper.storePendingHit(ragdollEntity.getUUID(), shooter, hit, ragdollEntity.level().getGameTime());
                    bestHit = new EntityHitResult(ragdollEntity, hit.worldHitPos());
                }
                continue;
            }
            if (entity instanceof com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity detachedBodyPartEntity) {
                VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(detachedBodyPartEntity, shooter, startVec, endVec);
                if (hit == null) {
                    continue;
                }
                double distance = startVec.distanceTo(hit.worldHitPos());
                if (distance < bestDistance) {
                    bestDistance = distance;
                    PreciseHitboxHelper.storePendingHit(detachedBodyPartEntity.getUUID(), shooter, hit, detachedBodyPartEntity.level().getGameTime());
                    bestHit = new EntityHitResult(detachedBodyPartEntity, hit.worldHitPos());
                }
                continue;
            }

            Vec3 hitPos = entity.getBoundingBox().clip(startVec, endVec).orElse(null);
            if (hitPos == null) {
                continue;
            }

            double distance = startVec.distanceTo(hitPos);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestHit = new EntityHitResult(entity, hitPos);
            }
        }

        for (Player player : level.players()) {
            if (!isValidTarget(shooter, player)) {
                continue;
            }
            VoxelHitResolver.ResolvedHit hit = VoxelHitResolver.resolve(player, startVec, endVec);
            if (hit == null) {
                continue;
            }

            double distance = startVec.distanceTo(hit.worldHitPos());
            if (distance < bestDistance) {
                bestDistance = distance;
                PreciseHitboxHelper.storePendingHit(player, shooter, hit);
                bestHit = new EntityHitResult(player, hit.worldHitPos());
            }
        }

        return bestHit;
    }

    private static boolean isValidTarget(Entity shooter, Entity target) {
        if (target == null || target == shooter || !target.isAlive() || !target.isPickable() || target.isSpectator()) {
            return false;
        }
        return shooter == null || !target.isPassengerOfSameVehicle(shooter);
    }

    private static BlockHitResult clipBlocks(Level level, Entity shooter, Vec3 startVec, Vec3 endVec) {
        return level.clip(new ClipContext(startVec, endVec, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
    }
}
