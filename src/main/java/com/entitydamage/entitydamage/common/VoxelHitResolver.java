package com.entitydamage.entitydamage.common;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class VoxelHitResolver {
    private VoxelHitResolver() {
    }

    public static ResolvedHit resolve(Player player, Entity bullet) {
        Vec3 motion = bullet.getDeltaMovement();
        Vec3 current = bullet.position();
        Vec3 previous = new Vec3(bullet.xOld, bullet.yOld, bullet.zOld);
        Entity owner = bullet instanceof Projectile projectile ? projectile.getOwner() : bullet;
        Vec3 hitboxOffset = TaczCompat.getPlayerHitboxOffset(player, owner);

        if (motion.lengthSqr() > 1.0E-6D) {
            ResolvedHit hit = trace(player, current, current.add(motion), hitboxOffset);
            if (hit != null) {
                return hit;
            }

            hit = trace(player, previous, current, hitboxOffset);
            if (hit != null) {
                return hit;
            }

            hit = trace(player, current.subtract(motion), current, hitboxOffset);
            if (hit != null) {
                return hit;
            }
        }

        return resolvePoint(player, player.position().add(0.0D, player.getBbHeight() * 0.7D, 0.0D), hitboxOffset);
    }

    public static ResolvedHit resolve(Player player, Vec3 hitPos) {
        return resolvePoint(player, hitPos, Vec3.ZERO);
    }

    public static ResolvedHit resolve(Player player, Entity traceContext, Vec3 worldStart, Vec3 worldEnd) {
        Entity owner = traceContext instanceof Projectile projectile ? projectile.getOwner() : traceContext;
        Vec3 hitboxOffset = TaczCompat.getPlayerHitboxOffset(player, owner);
        return trace(player, worldStart, worldEnd, hitboxOffset);
    }

    private static ResolvedHit resolvePoint(Player player, Vec3 hitPos, Vec3 hitboxOffset) {
        VoxelDamageState state = VoxelDamageManager.stateFor(player);
        Vec3 basePosition = player.position().add(hitboxOffset);
        PointCandidate best = null;

        VoxelPoseHelper.BodyPose pose = VoxelPoseHelper.capture(player);
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            VoxelPoseHelper.PartTransform transform = pose.part(part);
            if (transform == null) {
                continue;
            }

            VoxelPoseHelper.HitboxPointMetrics metrics = transform.hitboxMetrics(part, hitPos, basePosition, pose.bodyYawDegrees());
            ResolvedHit resolved = resolve(player, state, pose, part, hitPos, hitboxOffset);
            if (best == null || metrics.inside() || metrics.distanceToBoundsSqr() < best.distanceToBounds()) {
                best = new PointCandidate(resolved, metrics.distanceToBoundsSqr());
                if (metrics.inside()) {
                    break;
                }
            }
        }

        return best != null ? best.hit() : null;
    }

    public static ResolvedHit resolve(Player player, Vec3 worldStart, Vec3 worldEnd) {
        return trace(player, worldStart, worldEnd, Vec3.ZERO);
    }

    public static ResolvedHit resolve(Player player, VoxelBodyPart part, Vec3 hitPos) {
        return resolve(player, VoxelDamageManager.stateFor(player), VoxelPoseHelper.capture(player), part, hitPos);
    }

    public static AABB worldBounds(Player player, VoxelBodyPart part) {
        VoxelPoseHelper.BodyPose pose = VoxelPoseHelper.capture(player);
        return pose.part(part).worldBounds(player.position(), pose.bodyYawDegrees());
    }

    private static ResolvedHit resolve(Player player, VoxelDamageState state, VoxelPoseHelper.BodyPose pose, VoxelBodyPart part, Vec3 hitPos) {
        return resolve(player, state, pose, part, hitPos, Vec3.ZERO);
    }

    private static ResolvedHit resolve(Player player, VoxelDamageState state, VoxelPoseHelper.BodyPose pose, VoxelBodyPart part, Vec3 hitPos, Vec3 hitboxOffset) {
        Vec3 basePosition = player.position().add(hitboxOffset);
        Vec3 voxelPos = pose.part(part).resolveHit(part, hitPos, basePosition, pose.bodyYawDegrees());
        int index = part.index((int) voxelPos.x, (int) voxelPos.y, (int) voxelPos.z);
        HitMaterial material = state.materialAt(part, index);
        return new ResolvedHit(part, voxelPos.x, voxelPos.y, voxelPos.z, hitPos, 0.0D, 0.0D, 0.0D, material);
    }

    private static ResolvedHit trace(Player player, Vec3 worldStart, Vec3 worldEnd, Vec3 hitboxOffset) {
        VoxelDamageState state = VoxelDamageManager.stateFor(player);
        VoxelPoseHelper.BodyPose pose = VoxelPoseHelper.capture(player);
        Vec3 basePosition = player.position().add(hitboxOffset);
        PartHitboxTrace best = null;

        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            VoxelPoseHelper.PartTransform transform = pose.part(part);
            if (transform == null) {
                continue;
            }

            VoxelPoseHelper.HitboxTraceResult hitboxTrace = transform.traceHitbox(part, worldStart, worldEnd, basePosition, pose.bodyYawDegrees());
            if (hitboxTrace == null) {
                continue;
            }
            if (best == null || hitboxTrace.distanceToStart() < best.distanceToStart()) {
                best = new PartHitboxTrace(part, hitboxTrace);
            }
        }

        if (best == null) {
            return null;
        }

        VoxelPoseHelper.PartTransform transform = pose.part(best.part);
        Vec3 voxelPos = transform.resolveHit(best.part, best.trace.worldHitPos(), basePosition, pose.bodyYawDegrees());
        int index = best.part.index((int) voxelPos.x, (int) voxelPos.y, (int) voxelPos.z);
        HitMaterial material = state.materialAt(best.part, index);
        return new ResolvedHit(
                best.part,
                voxelPos.x,
                voxelPos.y,
                voxelPos.z,
                best.trace.worldHitPos(),
                best.trace.stepX(),
                best.trace.stepY(),
                best.trace.stepZ(),
                material
        );
    }

    public record ResolvedHit(
            VoxelBodyPart part,
            double voxelX,
            double voxelY,
            double voxelZ,
            Vec3 worldHitPos,
            double stepX,
            double stepY,
            double stepZ,
            HitMaterial material
    ) {
    }

    public enum HitMaterial {
        EMPTY,
        SHELL,
        FLESH,
        SKELETON
    }

    private record PartHitboxTrace(VoxelBodyPart part, VoxelPoseHelper.HitboxTraceResult trace) {
        private double distanceToStart() {
            return trace.distanceToStart();
        }
    }

    private record PointCandidate(ResolvedHit hit, double distanceToBounds) {
    }
}
