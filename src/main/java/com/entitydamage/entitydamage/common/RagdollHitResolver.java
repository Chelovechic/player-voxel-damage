package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity;
import com.entitydamage.entitydamage.common.entity.PoseDamageTargetEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RagdollHitResolver {
    private RagdollHitResolver() {
    }

    public static VoxelHitResolver.ResolvedHit resolve(PlayerRagdollEntity ragdoll, Entity bullet) {
        return resolve((PoseDamageTargetEntity) ragdoll, bullet);
    }

    public static VoxelHitResolver.ResolvedHit resolve(PoseDamageTargetEntity ragdoll, Entity bullet) {
        Vec3 motion = bullet.getDeltaMovement();
        Vec3 current = bullet.position();
        Vec3 previous = new Vec3(bullet.xOld, bullet.yOld, bullet.zOld);
        if (motion.lengthSqr() > 1.0E-6D) {
            VoxelHitResolver.ResolvedHit hit = trace(ragdoll, current, current.add(motion));
            if (hit != null) {
                return hit;
            }
            hit = trace(ragdoll, previous, current);
            if (hit != null) {
                return hit;
            }
            hit = trace(ragdoll, current.subtract(motion), current);
            if (hit != null) {
                return hit;
            }
        }
        return resolvePoint(ragdoll, ragdoll.modelBasePosition().add(0.0D, 0.9D, 0.0D));
    }

    public static VoxelHitResolver.ResolvedHit resolve(PlayerRagdollEntity ragdoll, Entity traceContext, Vec3 worldStart, Vec3 worldEnd) {
        return resolve((PoseDamageTargetEntity) ragdoll, traceContext, worldStart, worldEnd);
    }

    public static VoxelHitResolver.ResolvedHit resolve(PoseDamageTargetEntity ragdoll, Entity traceContext, Vec3 worldStart, Vec3 worldEnd) {
        return trace(ragdoll, worldStart, worldEnd);
    }

    public static VoxelHitResolver.ResolvedHit resolve(PlayerRagdollEntity ragdoll, Vec3 hitPos) {
        return resolve((PoseDamageTargetEntity) ragdoll, hitPos);
    }

    public static VoxelHitResolver.ResolvedHit resolve(PoseDamageTargetEntity ragdoll, Vec3 hitPos) {
        return resolvePoint(ragdoll, hitPos);
    }

    public static AABB worldBounds(PlayerRagdollEntity ragdoll) {
        return worldBounds((PoseDamageTargetEntity) ragdoll);
    }

    public static AABB worldBounds(PoseDamageTargetEntity ragdoll) {
        VoxelPoseSnapshot snapshot = ragdoll.poseSnapshot();
        if (snapshot == null) {
            return ragdoll.fallbackBounds();
        }
        VoxelPoseHelper.BodyPose pose = VoxelPoseHelper.capture(snapshot);
        AABB bounds = null;
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (!ragdoll.isPartVisible(part)) {
                continue;
            }
            VoxelPoseHelper.PartTransform transform = pose.part(part);
            if (transform == null) {
                continue;
            }
            AABB partBounds = transform.worldBounds(ragdoll.modelBasePosition(), snapshot.bodyYawDegrees());
            bounds = bounds == null ? partBounds : bounds.minmax(partBounds);
        }
        return bounds != null ? bounds : ragdoll.fallbackBounds();
    }

    public static AABB worldBounds(PlayerRagdollEntity ragdoll, VoxelBodyPart part) {
        return worldBounds((PoseDamageTargetEntity) ragdoll, part);
    }

    public static AABB worldBounds(PoseDamageTargetEntity ragdoll, VoxelBodyPart part) {
        VoxelPoseSnapshot snapshot = ragdoll.poseSnapshot();
        if (snapshot == null) {
            return ragdoll.fallbackBounds();
        }
        VoxelPoseHelper.PartTransform transform = VoxelPoseHelper.capture(snapshot).part(part);
        return transform != null && ragdoll.isPartVisible(part)
                ? transform.worldBounds(ragdoll.modelBasePosition(), snapshot.bodyYawDegrees())
                : ragdoll.fallbackBounds();
    }

    private static VoxelHitResolver.ResolvedHit resolvePoint(PoseDamageTargetEntity ragdoll, Vec3 hitPos) {
        VoxelPoseSnapshot snapshot = ragdoll.poseSnapshot();
        if (snapshot == null) {
            return null;
        }
        VoxelDamageState state = VoxelDamageManager.serverState(ragdoll.damageStateId());
        VoxelPoseHelper.BodyPose pose = VoxelPoseHelper.capture(snapshot);
        PointCandidate best = null;

        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (!ragdoll.isPartVisible(part)) {
                continue;
            }
            VoxelPoseHelper.PartTransform transform = pose.part(part);
            if (transform == null) {
                continue;
            }
            VoxelPoseHelper.HitboxPointMetrics metrics = transform.hitboxMetrics(part, hitPos, ragdoll.modelBasePosition(), snapshot.bodyYawDegrees());
            VoxelHitResolver.ResolvedHit resolved = resolve(ragdoll, state, pose, part, hitPos, snapshot);
            if (best == null || metrics.inside() || metrics.distanceToBoundsSqr() < best.distanceToBounds()) {
                best = new PointCandidate(resolved, metrics.distanceToBoundsSqr());
                if (metrics.inside()) {
                    break;
                }
            }
        }

        return best != null ? best.hit() : null;
    }

    private static VoxelHitResolver.ResolvedHit trace(PoseDamageTargetEntity ragdoll, Vec3 worldStart, Vec3 worldEnd) {
        VoxelPoseSnapshot snapshot = ragdoll.poseSnapshot();
        if (snapshot == null) {
            return null;
        }
        VoxelDamageState state = VoxelDamageManager.serverState(ragdoll.damageStateId());
        VoxelPoseHelper.BodyPose pose = VoxelPoseHelper.capture(snapshot);
        PartTrace best = null;

        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (!ragdoll.isPartVisible(part)) {
                continue;
            }
            VoxelPoseHelper.PartTransform transform = pose.part(part);
            if (transform == null) {
                continue;
            }
            VoxelPoseHelper.HitboxTraceResult trace = transform.traceHitbox(part, worldStart, worldEnd, ragdoll.modelBasePosition(), snapshot.bodyYawDegrees());
            if (trace == null) {
                continue;
            }
            if (best == null || trace.distanceToStart() < best.trace.distanceToStart()) {
                best = new PartTrace(part, trace);
            }
        }

        if (best == null) {
            return null;
        }

        VoxelPoseHelper.PartTransform transform = pose.part(best.part);
        Vec3 voxelPos = transform.resolveHit(best.part, best.trace.worldHitPos(), ragdoll.modelBasePosition(), snapshot.bodyYawDegrees());
        int index = best.part.index((int) voxelPos.x, (int) voxelPos.y, (int) voxelPos.z);
        VoxelHitResolver.HitMaterial material = state.materialAt(best.part, index);
        return new VoxelHitResolver.ResolvedHit(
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

    private static VoxelHitResolver.ResolvedHit resolve(
            PoseDamageTargetEntity ragdoll,
            VoxelDamageState state,
            VoxelPoseHelper.BodyPose pose,
            VoxelBodyPart part,
            Vec3 hitPos,
            VoxelPoseSnapshot snapshot
    ) {
        Vec3 voxelPos = pose.part(part).resolveHit(part, hitPos, ragdoll.modelBasePosition(), snapshot.bodyYawDegrees());
        int index = part.index((int) voxelPos.x, (int) voxelPos.y, (int) voxelPos.z);
        VoxelHitResolver.HitMaterial material = state.materialAt(part, index);
        return new VoxelHitResolver.ResolvedHit(part, voxelPos.x, voxelPos.y, voxelPos.z, hitPos, 0.0D, 0.0D, 0.0D, material);
    }

    private record PartTrace(VoxelBodyPart part, VoxelPoseHelper.HitboxTraceResult trace) {
    }

    private record PointCandidate(VoxelHitResolver.ResolvedHit hit, double distanceToBounds) {
    }
}
