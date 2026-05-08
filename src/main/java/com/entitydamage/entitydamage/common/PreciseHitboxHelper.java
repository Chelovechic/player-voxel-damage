package com.entitydamage.entitydamage.common;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

public final class PreciseHitboxHelper {
    private PreciseHitboxHelper() {
    }

    @Nullable
    public static EntityHitResult getEntityHitResult(
            Level level,
            Entity source,
            Vec3 start,
            Vec3 end,
            AABB searchBox,
            Predicate<Entity> predicate,
            double maxDistance,
            float inflate,
            boolean useTargetPickRadius
    ) {
        double bestDistance = maxDistance;
        Entity bestEntity = null;
        Vec3 bestHitPos = null;

        for (Entity target : level.getEntities(source, searchBox, predicate)) {
            if (target instanceof Player) {
                continue;
            }
            if (target instanceof com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity ragdollEntity) {
                VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(ragdollEntity, source, start, end);
                if (hit == null) {
                    continue;
                }
                double distance = start.distanceToSqr(hit.worldHitPos());
                if (distance < bestDistance || bestDistance == 0.0D) {
                    bestDistance = distance;
                    bestEntity = ragdollEntity;
                    bestHitPos = hit.worldHitPos();
                    storePendingHit(ragdollEntity.getUUID(), source, hit, ragdollEntity.level().getGameTime());
                }
                continue;
            }
            if (target instanceof com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity detachedBodyPartEntity) {
                VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(detachedBodyPartEntity, source, start, end);
                if (hit == null) {
                    continue;
                }
                double distance = start.distanceToSqr(hit.worldHitPos());
                if (distance < bestDistance || bestDistance == 0.0D) {
                    bestDistance = distance;
                    bestEntity = detachedBodyPartEntity;
                    bestHitPos = hit.worldHitPos();
                    storePendingHit(detachedBodyPartEntity.getUUID(), source, hit, detachedBodyPartEntity.level().getGameTime());
                }
                continue;
            }

            float targetInflate = useTargetPickRadius ? target.getPickRadius() : inflate;
            HitCandidate candidate = clipVanillaTarget(source, target, start, end, bestDistance, targetInflate);
            if (candidate == null) {
                continue;
            }

            bestDistance = candidate.distanceToStartSqr();
            bestEntity = target;
            bestHitPos = candidate.hitPos();
        }

        EntityHitResult precisePlayerHit = findNearestPlayerHit(level, source, start, end, predicate, bestDistance);
        if (precisePlayerHit != null) {
            bestEntity = precisePlayerHit.getEntity();
            bestHitPos = precisePlayerHit.getLocation();
        }

        return bestEntity != null && bestHitPos != null ? new EntityHitResult(bestEntity, bestHitPos) : null;
    }

    @Nullable
    public static EntityHitResult findNearestPlayerHit(
            Level level,
            Entity source,
            Vec3 start,
            Vec3 end,
            Predicate<Entity> predicate,
            double maxDistanceSqr
    ) {
        double bestDistance = maxDistanceSqr;
        EntityHitResult bestHit = null;

        for (Player player : level.players()) {
            if (!isValidTarget(source, player, predicate)) {
                continue;
            }

            VoxelHitResolver.ResolvedHit hit = VoxelHitResolver.resolve(player, source, start, end);
            if (hit == null) {
                continue;
            }

            double distance = start.distanceToSqr(hit.worldHitPos());
            if (distance >= bestDistance && bestDistance != 0.0D) {
                continue;
            }
            if (player.getRootVehicle() == source.getRootVehicle() && bestDistance != 0.0D) {
                continue;
            }

            bestDistance = distance;
            bestHit = new EntityHitResult(player, hit.worldHitPos());
            storePendingHit(player, source, hit);
        }

        return bestHit;
    }

    @Nullable
    public static VoxelHitResolver.ResolvedHit resolveMeleeHit(Player target, LivingEntity attacker) {
        Vec3 start = attacker.getEyePosition();
        Vec3 end = start.add(attacker.getViewVector(1.0F).scale(6.0D));
        return VoxelHitResolver.resolve(target, attacker, start, end);
    }

    public static void storePendingHit(Player target, Entity source, VoxelHitResolver.ResolvedHit hit) {
        if (target.level().isClientSide() || source == null) {
            return;
        }
        storePendingHit(target.getUUID(), source, hit, target.level().getGameTime());
    }

    public static void storePendingHit(UUID targetId, Entity source, VoxelHitResolver.ResolvedHit hit, long gameTime) {
        if (source == null || source.level().isClientSide()) {
            return;
        }
        VoxelDamageManager.storePendingHit(targetId, source.getUUID(), hit, gameTime, DamageImpactProfiles.isDirectExplosiveProjectile(source));
    }

    @Nullable
    private static HitCandidate clipVanillaTarget(
            Entity source,
            Entity target,
            Vec3 start,
            Vec3 end,
            double bestDistanceSqr,
            float inflate
    ) {
        AABB inflatedBox = target.getBoundingBox().inflate(inflate);
        Optional<Vec3> optionalHit = inflatedBox.clip(start, end);
        if (inflatedBox.contains(start)) {
            if (bestDistanceSqr >= 0.0D) {
                return new HitCandidate(optionalHit.orElse(start), 0.0D);
            }
            return null;
        }
        if (optionalHit.isEmpty()) {
            return null;
        }

        Vec3 hitPos = optionalHit.get();
        double distance = start.distanceToSqr(hitPos);
        if (distance < bestDistanceSqr || bestDistanceSqr == 0.0D) {
            if (target.getRootVehicle() == source.getRootVehicle()) {
                return bestDistanceSqr == 0.0D ? new HitCandidate(hitPos, distance) : null;
            }
            return new HitCandidate(hitPos, distance);
        }
        return null;
    }

    private static boolean isValidTarget(Entity source, Entity target, Predicate<Entity> predicate) {
        if (target == null || target == source || !predicate.test(target)) {
            return false;
        }
        return target.isAlive() && target.isPickable() && !target.isSpectator();
    }

    private record HitCandidate(Vec3 hitPos, double distanceToStartSqr) {
    }
}
