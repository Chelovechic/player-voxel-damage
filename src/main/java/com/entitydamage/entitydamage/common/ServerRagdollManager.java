package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity;
import com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity;
import com.entitydamage.entitydamage.common.physx.PlayerRagdollRig;
import com.entitydamage.entitydamage.common.physx.RagdollPhysicsWorld;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ServerRagdollManager {
    private static final int ALL_PARTS_MASK = (1 << VoxelBodyPart.values().length) - 1;
    private static final Map<ResourceKey<Level>, LevelState> LEVEL_STATES = new HashMap<>();

    private ServerRagdollManager() {
    }

    public static void track(PlayerRagdollEntity entity) {
        if (!(entity.level() instanceof ServerLevel serverLevel) || entity.isRemoved()) {
            return;
        }
        LevelState state = LEVEL_STATES.computeIfAbsent(serverLevel.dimension(), ignored -> new LevelState(serverLevel));
        state.track(entity);
    }

    public static void untrack(PlayerRagdollEntity entity) {
        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelState state = LEVEL_STATES.get(serverLevel.dimension());
        if (state == null) {
            return;
        }
        state.untrack(entity);
        if (state.isEmpty()) {
            state.destroy();
            LEVEL_STATES.remove(serverLevel.dimension());
        }
    }

    public static void applyImpactImpulse(PlayerRagdollEntity entity, Vec3 hitPos, Vec3 velocity, float amount, boolean bodyBiased) {
        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelState state = LEVEL_STATES.get(serverLevel.dimension());
        if (state == null) {
            return;
        }
        PlayerRagdollRig rig = state.rigs.get(entity.getUUID());
        if (rig != null) {
            rig.applyImpactImpulse(hitPos, velocity, amount, bodyBiased);
        }
    }

    public static void applyExplosionImpulse(ServerLevel level, Vec3 center, float strength, double radius) {
        LevelState state = LEVEL_STATES.get(level.dimension());
        if (state == null) {
            return;
        }
        state.applyExplosionImpulse(center, strength, radius);
    }

    public static void applyExplosionImpulse(PlayerRagdollEntity entity, Vec3 center, float strength) {
        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelState state = LEVEL_STATES.get(serverLevel.dimension());
        if (state == null) {
            return;
        }
        PlayerRagdollRig rig = state.rigs.get(entity.getUUID());
        if (rig != null) {
            rig.applyExplosionImpulse(center, strength);
        }
    }

    public static void scheduleDetach(PlayerRagdollEntity entity, int partMask, Vec3 origin, double baseSpeed) {
        scheduleDetach(entity, partMask, origin, baseSpeed, 0);
    }

    public static void scheduleDetach(PlayerRagdollEntity entity, int partMask, Vec3 origin, double baseSpeed, int groundBloodTrailTicks) {
        if (partMask == 0 || !(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelState state = LEVEL_STATES.computeIfAbsent(serverLevel.dimension(), ignored -> new LevelState(serverLevel));
        state.track(entity);
        state.syncEntityPose(entity);
        state.scheduleDetach(entity, new PendingDetachment(partMask, origin, baseSpeed, Math.max(0, groundBloodTrailTicks)));
    }

    public static void syncNow(PlayerRagdollEntity entity) {
        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelState state = LEVEL_STATES.computeIfAbsent(serverLevel.dimension(), ignored -> new LevelState(serverLevel));
        state.track(entity);
        state.syncEntityPose(entity);
    }

    public static void detachNow(PlayerRagdollEntity entity, int partMask, Vec3 origin, double baseSpeed) {
        detachNow(entity, partMask, origin, baseSpeed, 0);
    }

    public static void detachNow(PlayerRagdollEntity entity, int partMask, Vec3 origin, double baseSpeed, int groundBloodTrailTicks) {
        if (partMask == 0 || !(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelState state = LEVEL_STATES.computeIfAbsent(serverLevel.dimension(), ignored -> new LevelState(serverLevel));
        state.track(entity);
        state.syncEntityPose(entity);
        state.detachNow(entity, new PendingDetachment(partMask, origin, baseSpeed, Math.max(0, groundBloodTrailTicks)));
    }

    public static void tick(ServerLevel serverLevel) {
        LevelState state = LEVEL_STATES.get(serverLevel.dimension());
        if (state == null) {
            return;
        }
        state.tick();
        if (state.isEmpty()) {
            state.destroy();
            LEVEL_STATES.remove(serverLevel.dimension());
        }
    }

    private static final class LevelState {
        private final ServerLevel level;
        private final RagdollPhysicsWorld physicsWorld;
        private final Map<UUID, PlayerRagdollEntity> entities = new HashMap<>();
        private final Map<UUID, PlayerRagdollRig> rigs = new HashMap<>();
        private final Map<UUID, PendingDetachment> pendingDetachments = new HashMap<>();
        private final Map<UUID, Long> lastFallImpactTick = new HashMap<>();
        private final Set<UUID> deferredUntracks = new HashSet<>();
        private boolean ticking;

        private LevelState(ServerLevel level) {
            this.level = level;
            this.physicsWorld = new RagdollPhysicsWorld(level);
        }

        private void track(PlayerRagdollEntity entity) {
            deferredUntracks.remove(entity.getUUID());
            entities.put(entity.getUUID(), entity);
            rigs.computeIfAbsent(entity.getUUID(), ignored -> new PlayerRagdollRig(
                    physicsWorld,
                    false,
                    entity.position(),
                    entity.initialBodyYawDegrees(),
                    entity.initialCrouching(),
                    entity.initialVelocity()
            ));
        }

        private void untrack(PlayerRagdollEntity entity) {
            if (ticking) {
                deferredUntracks.add(entity.getUUID());
                return;
            }
            removeTracked(entity.getUUID());
        }

        private void removeTracked(UUID entityId) {
            deferredUntracks.remove(entityId);
            entities.remove(entityId);
            pendingDetachments.remove(entityId);
            lastFallImpactTick.remove(entityId);
            PlayerRagdollRig rig = rigs.remove(entityId);
            if (rig != null) {
                rig.destroy();
            }
        }

        private void scheduleDetach(PlayerRagdollEntity entity, PendingDetachment detachment) {
            pendingDetachments.merge(entity.getUUID(), detachment, PendingDetachment::merge);
        }

        private void detachNow(PlayerRagdollEntity entity, PendingDetachment detachment) {
            if (ticking) {
                scheduleDetach(entity, detachment);
                return;
            }
            executeDetachment(entity, detachment);
        }

        private void applyExplosionImpulse(Vec3 center, float strength, double radius) {
            double radiusSq = radius * radius;
            for (Map.Entry<UUID, PlayerRagdollRig> entry : new ArrayList<>(rigs.entrySet())) {
                PlayerRagdollEntity entity = entities.get(entry.getKey());
                if (entity == null || entity.isRemoved() || entity.position().distanceToSqr(center) > radiusSq) {
                    continue;
                }
                entry.getValue().applyExplosionImpulse(center, Math.max(2.8F, strength * 2.1F));
            }
        }

        private void tick() {
            flushDeferredUntracks();
            Iterator<Map.Entry<UUID, PlayerRagdollEntity>> iterator = entities.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, PlayerRagdollEntity> entry = iterator.next();
                PlayerRagdollEntity entity = entry.getValue();
                if (entity == null || entity.isRemoved() || entity.level() != level) {
                    PlayerRagdollRig rig = rigs.remove(entry.getKey());
                    if (rig != null) {
                        rig.destroy();
                    }
                    pendingDetachments.remove(entry.getKey());
                    lastFallImpactTick.remove(entry.getKey());
                    iterator.remove();
                }
            }
            if (entities.isEmpty()) {
                return;
            }

            ticking = true;
            try {
                ArrayList<PlayerRagdollRig> activeRigs = new ArrayList<>(rigs.values());
                for (PlayerRagdollRig rig : activeRigs) {
                    rig.beginTick();
                }
                physicsWorld.simulate(activeRigs);
                for (Map.Entry<UUID, PlayerRagdollRig> entry : new ArrayList<>(rigs.entrySet())) {
                    if (deferredUntracks.contains(entry.getKey())) {
                        continue;
                    }
                    PlayerRagdollEntity entity = entities.get(entry.getKey());
                    PlayerRagdollRig rig = entry.getValue();
                    if (entity == null || rig == null || entity.isRemoved()) {
                        continue;
                    }
                    rig.captureCurrentState();
                    Vec3 syncPos = rig.entitySyncPosition();
                    entity.applyServerPose(rig.captureSnapshot(syncPos), syncPos, rig.entitySyncVelocity());
                    softenEntityWalkCollision(entity, rig);
                    maybeApplyFallDamage(entity, rig);
                    maybeDetachParts(entity);
                    if (!entity.isRemoved() && !deferredUntracks.contains(entry.getKey())) {
                        entity.syncPoseToTracking();
                    }
                }
            } finally {
                ticking = false;
                flushDeferredUntracks();
            }
        }

        private void syncEntityPose(PlayerRagdollEntity entity) {
            PlayerRagdollRig rig = rigs.get(entity.getUUID());
            if (rig == null || entity.isRemoved()) {
                return;
            }
            rig.captureCurrentState();
            Vec3 syncPos = rig.entitySyncPosition();
            entity.applyServerPose(rig.captureSnapshot(syncPos), syncPos, rig.entitySyncVelocity());
        }

        private void maybeApplyFallDamage(PlayerRagdollEntity entity, PlayerRagdollRig rig) {
            Vec3 syncVelocity = rig.entitySyncVelocity();
            double downwardSpeed = Math.max(0.0D, -syncVelocity.y);
            double speedPerSecond = syncVelocity.length() * 20.0D;
            boolean downwardImpact = downwardSpeed >= 0.24D;
            boolean highSpeedImpact = speedPerSecond >= 10.0D;
            if (!downwardImpact && !highSpeedImpact) {
                return;
            }
            long gameTime = level.getGameTime();
            long lastTick = lastFallImpactTick.getOrDefault(entity.getUUID(), Long.MIN_VALUE);
            if (gameTime - lastTick < 6L) {
                return;
            }
            VoxelBodyPart impactPart = downwardImpact ? lowestVisiblePart(entity) : leadingVisiblePart(entity, syncVelocity);
            if (impactPart == null) {
                return;
            }
            AABB partBounds = RagdollHitResolver.worldBounds(entity, impactPart);
            Vec3 probeStart;
            Vec3 probeEnd;
            Vec3 impactPoint;
            Vec3 impactNormal;
            double impactStrength;
            if (downwardImpact) {
                probeStart = new Vec3(partBounds.getCenter().x, partBounds.minY + 0.14D, partBounds.getCenter().z);
                probeEnd = probeStart.add(0.0D, -0.65D, 0.0D);
                impactPoint = new Vec3(partBounds.getCenter().x, partBounds.minY + 0.012D, partBounds.getCenter().z);
                impactNormal = new Vec3(0.0D, 1.0D, 0.0D);
                impactStrength = downwardSpeed * 10.0D;
            } else {
                Vec3 direction = syncVelocity.normalize();
                probeStart = partBounds.getCenter().subtract(direction.scale(0.14D));
                probeEnd = probeStart.add(direction.scale(0.70D));
                impactPoint = pointOnBounds(partBounds, direction);
                impactNormal = direction.scale(-1.0D);
                impactStrength = speedPerSecond * 0.85D;
            }
            BlockHitResult blockHit = level.clip(new ClipContext(probeStart, probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            if (blockHit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(entity, impactPoint);
            if (hit == null) {
                return;
            }
            VoxelDamageState state = VoxelDamageManager.serverState(entity.getUUID());
            boolean changed = state.applyImpact(
                    hit.part(),
                    hit.voxelX(),
                    hit.voxelY(),
                    hit.voxelZ(),
                    impactNormal.x,
                    impactNormal.y,
                    impactNormal.z,
                    hit.material(),
                    DamageImpactProfiles.fallImpact(impactStrength)
            );
            if (changed) {
                VoxelDamageManager.syncTracking(entity, entity.getUUID());
                BloodEffects.spawnFallBlood(level, blockHit.getLocation(), impactStrength);
            }
            lastFallImpactTick.put(entity.getUUID(), gameTime);
        }

        private Vec3 pointOnBounds(AABB bounds, Vec3 direction) {
            Vec3 center = bounds.getCenter();
            double absX = Math.max(1.0E-6D, Math.abs(direction.x));
            double absY = Math.max(1.0E-6D, Math.abs(direction.y));
            double absZ = Math.max(1.0E-6D, Math.abs(direction.z));
            double scaleX = (bounds.getXsize() * 0.5D) / absX;
            double scaleY = (bounds.getYsize() * 0.5D) / absY;
            double scaleZ = (bounds.getZsize() * 0.5D) / absZ;
            double scale = Math.min(scaleX, Math.min(scaleY, scaleZ)) * 0.92D;
            return center.add(direction.scale(scale));
        }

        private void maybeDetachParts(PlayerRagdollEntity entity) {
            PendingDetachment detachment = pendingDetachments.remove(entity.getUUID());
            if (detachment == null || entity.poseSnapshot() == null) {
                if (detachment != null) {
                    pendingDetachments.put(entity.getUUID(), detachment);
                }
                return;
            }
            executeDetachment(entity, detachment);
        }

        private void softenEntityWalkCollision(PlayerRagdollEntity entity, PlayerRagdollRig rig) {
            AABB baseBounds = rig.physicsBounds();
            AABB bounds = baseBounds.inflate(0.06D, 0.03D, 0.06D);
            for (var living : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, bounds, other -> other.isAlive() && !other.isSpectator())) {
                AABB otherBox = living.getBoundingBox();
                if (!otherBox.inflate(0.02D, 0.01D, 0.02D).intersects(baseBounds)) {
                    continue;
                }
                double overlapX = Math.min(baseBounds.maxX, otherBox.maxX) - Math.max(baseBounds.minX, otherBox.minX);
                double overlapZ = Math.min(baseBounds.maxZ, otherBox.maxZ) - Math.max(baseBounds.minZ, otherBox.minZ);
                if (overlapX <= 0.0D || overlapZ <= 0.0D) {
                    continue;
                }
                Vec3 horizontal = new Vec3(living.getDeltaMovement().x, 0.0D, living.getDeltaMovement().z);
                double horizontalSpeed = horizontal.length();
                boolean standingOnTop = otherBox.minY >= baseBounds.minY - 0.04D && otherBox.minY <= baseBounds.maxY + 0.04D;
                Vec3 push = horizontalSpeed > 1.0E-4D
                        ? horizontal.normalize().scale((standingOnTop ? 0.012D : 0.008D) + Math.min(0.012D, horizontalSpeed * 0.035D))
                        : new Vec3(0.0D, 0.0D, 0.0D);
                if (standingOnTop) {
                    push = push.add(0.0D, 0.010D, 0.0D);
                }
                if (push.lengthSqr() > 1.0E-6D) {
                    rig.applyImpactImpulse(otherBox.getCenter(), push, 0.9F, false);
                }
            }
        }

        private void executeDetachment(PlayerRagdollEntity entity, PendingDetachment detachment) {
            PlayerRagdollRig rig = rigs.get(entity.getUUID());
            if (rig == null) {
                pendingDetachments.put(entity.getUUID(), detachment);
                return;
            }
            boolean detachEverything = (detachment.partMask() & (1 << VoxelBodyPart.BODY.ordinal())) != 0;
            int requestedMask = detachEverything ? remainingVisibleMask(entity) : detachment.partMask();
            int executedMask = 0;
            int ordinal = 0;
            for (VoxelBodyPart part : VoxelBodyPart.values()) {
                int bit = 1 << part.ordinal();
                if ((requestedMask & bit) == 0 || !entity.isPartVisible(part)) {
                    continue;
                }
                DetachedBodyPartEntity detached = ModEntities.DETACHED_BODY_PART.get().create(level);
                if (detached == null) {
                    continue;
                }
                Vec3 partCenter = RagdollHitResolver.worldBounds(entity, part).getCenter();
                Vec3 direction = partCenter.subtract(detachment.origin());
                if (direction.lengthSqr() < 1.0E-6D) {
                    direction = new Vec3(level.random.nextDouble() - 0.5D, level.random.nextDouble() * 0.4D + 0.2D, level.random.nextDouble() - 0.5D);
                }
                Vec3 radial = direction.normalize();
                Vec3 swirl = new Vec3(-radial.z, 0.12D + level.random.nextDouble() * 0.22D, radial.x);
                if (swirl.lengthSqr() > 1.0E-6D) {
                    swirl = swirl.normalize().scale((level.random.nextDouble() - 0.5D) * detachment.baseSpeed() * 0.34D);
                }
                double partSpeedMultiplier = switch (part) {
                    case BODY -> 1.12D;
                    case RIGHT_LEG, LEFT_LEG -> 1.18D;
                    case HEAD -> 1.02D;
                    default -> 0.94D;
                };
                double upwardBoost = switch (part) {
                    case BODY -> 0.13D;
                    case RIGHT_LEG, LEFT_LEG -> 0.12D;
                    case HEAD -> 0.09D;
                    default -> 0.07D;
                };
                if (detachEverything) {
                    partSpeedMultiplier += 0.08D;
                    upwardBoost += 0.03D;
                }
                Vec3 launchVelocity = radial.scale(detachment.baseSpeed() * partSpeedMultiplier * (1.0D + ordinal * 0.12D))
                        .add(swirl)
                        .add(0.0D, upwardBoost + level.random.nextDouble() * 0.08D, 0.0D)
                        .add(entity.getDeltaMovement().scale(detachEverything ? 0.82D : 0.55D));
                if (part == VoxelBodyPart.BODY || part == VoxelBodyPart.RIGHT_LEG || part == VoxelBodyPart.LEFT_LEG) {
                    Vec3 horizontal = new Vec3(launchVelocity.x, 0.0D, launchVelocity.z);
                    if (horizontal.lengthSqr() < 0.012D) {
                        Vec3 nudge = new Vec3(level.random.nextDouble() - 0.5D, 0.0D, level.random.nextDouble() - 0.5D);
                        if (nudge.lengthSqr() < 1.0E-6D) {
                            nudge = new Vec3(1.0D, 0.0D, 0.0D);
                        }
                        double nudgeStrength = part == VoxelBodyPart.BODY ? 0.18D : 0.14D;
                        launchVelocity = launchVelocity.add(nudge.normalize().scale(nudgeStrength));
                    }
                }
                detached.bindFrom(entity, part, launchVelocity, detachment.groundBloodTrailTicks());
                level.addFreshEntity(detached);
                if (part != VoxelBodyPart.BODY) {
                    rig.detach(part);
                }
                executedMask |= bit;
                ordinal++;
                DamageEventTracker.clearPartHistory(entity.getUUID(), part);
            }
            if (executedMask != 0) {
                entity.hideParts(executedMask);
                if (detachEverything || remainingVisibleMask(entity) == 0) {
                    entity.discard();
                } else {
                    Vec3 syncPos = rig.entitySyncPosition();
                    entity.applyServerPose(rig.captureSnapshot(syncPos), syncPos, rig.entitySyncVelocity());
                }
            }
        }

        private VoxelBodyPart lowestVisiblePart(PlayerRagdollEntity entity) {
            VoxelBodyPart bestPart = null;
            double bestY = Double.POSITIVE_INFINITY;
            for (VoxelBodyPart part : VoxelBodyPart.values()) {
                if (!entity.isPartVisible(part)) {
                    continue;
                }
                AABB bounds = RagdollHitResolver.worldBounds(entity, part);
                if (bounds.minY < bestY) {
                    bestY = bounds.minY;
                    bestPart = part;
                }
            }
            return bestPart;
        }

        private VoxelBodyPart leadingVisiblePart(PlayerRagdollEntity entity, Vec3 velocity) {
            if (velocity.lengthSqr() < 1.0E-6D) {
                return lowestVisiblePart(entity);
            }
            Vec3 direction = velocity.normalize();
            VoxelBodyPart bestPart = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (VoxelBodyPart part : VoxelBodyPart.values()) {
                if (!entity.isPartVisible(part)) {
                    continue;
                }
                Vec3 offset = RagdollHitResolver.worldBounds(entity, part).getCenter().subtract(entity.position());
                double score = offset.dot(direction);
                if (score > bestScore) {
                    bestScore = score;
                    bestPart = part;
                }
            }
            return bestPart;
        }

        private boolean isEmpty() {
            return entities.isEmpty();
        }

        private void flushDeferredUntracks() {
            if (deferredUntracks.isEmpty()) {
                return;
            }
            for (UUID entityId : new ArrayList<>(deferredUntracks)) {
                removeTracked(entityId);
            }
            deferredUntracks.clear();
        }

        private int remainingVisibleMask(PlayerRagdollEntity entity) {
            int mask = 0;
            for (VoxelBodyPart part : VoxelBodyPart.values()) {
                if (entity.isPartVisible(part)) {
                    mask |= 1 << part.ordinal();
                }
            }
            return mask & ALL_PARTS_MASK;
        }

        private void destroy() {
            for (PlayerRagdollRig rig : rigs.values()) {
                rig.destroy();
            }
            rigs.clear();
            entities.clear();
            pendingDetachments.clear();
            lastFallImpactTick.clear();
            deferredUntracks.clear();
            physicsWorld.destroy();
        }
    }

    private record PendingDetachment(int partMask, Vec3 origin, double baseSpeed, int groundBloodTrailTicks) {
        private PendingDetachment merge(PendingDetachment other) {
            return new PendingDetachment(
                    this.partMask | other.partMask,
                    other.origin,
                    Math.max(this.baseSpeed, other.baseSpeed),
                    Math.max(this.groundBloodTrailTicks, other.groundBloodTrailTicks)
            );
        }
    }
}
