package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity;
import com.entitydamage.entitydamage.common.physx.DetachedBodyPartRig;
import com.entitydamage.entitydamage.common.physx.RagdollPhysicsWorld;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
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

public final class ServerDetachedPartManager {
    private static final Map<ResourceKey<Level>, LevelState> LEVEL_STATES = new HashMap<>();

    private ServerDetachedPartManager() {
    }

    public static void track(DetachedBodyPartEntity entity) {
        if (!(entity.level() instanceof ServerLevel serverLevel) || entity.isRemoved()) {
            return;
        }
        LevelState state = LEVEL_STATES.computeIfAbsent(serverLevel.dimension(), ignored -> new LevelState(serverLevel));
        state.track(entity);
    }

    public static void untrack(DetachedBodyPartEntity entity) {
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

    public static void applyImpactImpulse(DetachedBodyPartEntity entity, Vec3 hitPos, Vec3 velocity, float amount) {
        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelState state = LEVEL_STATES.get(serverLevel.dimension());
        if (state == null) {
            return;
        }
        DetachedBodyPartRig rig = state.rigs.get(entity.getUUID());
        if (rig != null) {
            rig.applyImpactImpulse(hitPos, velocity, amount);
        }
    }

    public static void applyExplosionImpulse(ServerLevel level, Vec3 center, float strength, double radius) {
        LevelState state = LEVEL_STATES.get(level.dimension());
        if (state == null) {
            return;
        }
        for (Map.Entry<UUID, DetachedBodyPartRig> entry : state.rigs.entrySet()) {
            DetachedBodyPartEntity entity = state.entities.get(entry.getKey());
            if (entity == null || entity.isRemoved() || entity.position().distanceToSqr(center) > radius * radius) {
                continue;
            }
            entry.getValue().applyExplosionImpulse(center, strength);
        }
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
        private final Map<UUID, DetachedBodyPartEntity> entities = new HashMap<>();
        private final Map<UUID, DetachedBodyPartRig> rigs = new HashMap<>();
        private final Map<UUID, Long> lastLandingBloodTick = new HashMap<>();
        private final Map<UUID, Long> lastTrailBloodTick = new HashMap<>();
        private final Set<UUID> deferredUntracks = new HashSet<>();
        private boolean ticking;

        private LevelState(ServerLevel level) {
            this.level = level;
            this.physicsWorld = new RagdollPhysicsWorld(level);
        }

        private void track(DetachedBodyPartEntity entity) {
            deferredUntracks.remove(entity.getUUID());
            entities.put(entity.getUUID(), entity);
            rigs.computeIfAbsent(entity.getUUID(), ignored -> new DetachedBodyPartRig(
                    physicsWorld,
                    entity.bodyPart(),
                    entity.poseSnapshot().part(entity.bodyPart()),
                    entity.position(),
                    entity.initialVelocity()
            ));
        }

        private void untrack(DetachedBodyPartEntity entity) {
            if (ticking) {
                deferredUntracks.add(entity.getUUID());
                return;
            }
            removeTracked(entity.getUUID());
        }

        private void removeTracked(UUID entityId) {
            deferredUntracks.remove(entityId);
            entities.remove(entityId);
            lastLandingBloodTick.remove(entityId);
            lastTrailBloodTick.remove(entityId);
            DetachedBodyPartRig rig = rigs.remove(entityId);
            if (rig != null) {
                rig.destroy();
            }
        }

        private void tick() {
            flushDeferredUntracks();
            Iterator<Map.Entry<UUID, DetachedBodyPartEntity>> iterator = entities.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, DetachedBodyPartEntity> entry = iterator.next();
                DetachedBodyPartEntity entity = entry.getValue();
                if (entity == null || entity.isRemoved() || entity.level() != level) {
                    DetachedBodyPartRig rig = rigs.remove(entry.getKey());
                    if (rig != null) {
                        rig.destroy();
                    }
                    iterator.remove();
                }
            }
            if (entities.isEmpty()) {
                return;
            }

            ticking = true;
            try {
                ArrayList<DetachedBodyPartRig> activeRigs = new ArrayList<>(rigs.values());
                for (DetachedBodyPartRig rig : activeRigs) {
                    rig.beginTick();
                }
                physicsWorld.simulate(activeRigs);
                for (Map.Entry<UUID, DetachedBodyPartRig> entry : new ArrayList<>(rigs.entrySet())) {
                    if (deferredUntracks.contains(entry.getKey())) {
                        continue;
                    }
                    DetachedBodyPartEntity entity = entities.get(entry.getKey());
                    DetachedBodyPartRig rig = entry.getValue();
                    if (entity == null || rig == null || entity.isRemoved()) {
                        continue;
                    }
                    rig.captureCurrentState();
                    Vec3 syncPos = rig.entitySyncPosition();
                    entity.applyServerPose(rig.captureSnapshot(syncPos), syncPos, rig.entitySyncVelocity());
                    softenEntityCollision(rig);
                    maybeSpawnHitBleeding(entity, rig);
                    maybeSpawnTrailBlood(entity, rig);
                    maybeSpawnLandingBlood(entity, rig);
                    if (!entity.isRemoved() && !deferredUntracks.contains(entry.getKey())) {
                        entity.syncPoseToTracking();
                    }
                }
            } finally {
                ticking = false;
                flushDeferredUntracks();
            }
        }

        private void softenEntityCollision(DetachedBodyPartRig rig) {
            var baseBounds = rig.physicsBounds();
            var bounds = baseBounds.inflate(0.05D, 0.03D, 0.05D);
            for (var living : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, bounds, other -> other.isAlive() && !other.isSpectator())) {
                var otherBox = living.getBoundingBox();
                if (!otherBox.inflate(0.02D, 0.01D, 0.02D).intersects(baseBounds)) {
                    continue;
                }
                double overlapX = Math.min(baseBounds.maxX, otherBox.maxX) - Math.max(baseBounds.minX, otherBox.minX);
                double overlapZ = Math.min(baseBounds.maxZ, otherBox.maxZ) - Math.max(baseBounds.minZ, otherBox.minZ);
                if (overlapX <= 0.0D || overlapZ <= 0.0D) {
                    continue;
                }
                Vec3 horizontal = new Vec3(living.getDeltaMovement().x, 0.0D, living.getDeltaMovement().z);
                boolean standingOnTop = otherBox.minY >= baseBounds.minY - 0.04D && otherBox.minY <= baseBounds.maxY + 0.04D;
                Vec3 push = horizontal.lengthSqr() > 1.0E-6D
                        ? horizontal.normalize().scale((standingOnTop ? 0.016D : 0.010D) + Math.min(0.012D, horizontal.length() * 0.04D))
                        : new Vec3(0.0D, 0.0D, 0.0D);
                if (standingOnTop) {
                    push = push.add(0.0D, 0.010D, 0.0D);
                }
                if (push.lengthSqr() > 1.0E-6D) {
                    rig.applyImpactImpulse(otherBox.getCenter(), push, 0.9F);
                }
            }
        }

        private void maybeSpawnLandingBlood(DetachedBodyPartEntity entity, DetachedBodyPartRig rig) {
            double downwardSpeed = Math.max(0.0D, -rig.entitySyncVelocity().y);
            if (downwardSpeed < 0.18D) {
                return;
            }
            long gameTime = level.getGameTime();
            long lastTick = lastLandingBloodTick.getOrDefault(entity.getUUID(), Long.MIN_VALUE);
            if (gameTime - lastTick < 8L) {
                return;
            }
            var bounds = rig.physicsBounds();
            Vec3 probeStart = new Vec3(bounds.getCenter().x, bounds.minY + 0.06D, bounds.getCenter().z);
            Vec3 probeEnd = probeStart.add(0.0D, -0.30D, 0.0D);
            BlockHitResult blockHit = level.clip(new ClipContext(probeStart, probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            if (blockHit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            BloodEffects.spawnFallBlood(level, blockHit.getLocation(), downwardSpeed * 8.0D);
            lastLandingBloodTick.put(entity.getUUID(), gameTime);
        }

        private void maybeSpawnTrailBlood(DetachedBodyPartEntity entity, DetachedBodyPartRig rig) {
            if (entity.groundBloodTrailTicks() <= 0) {
                return;
            }
            long gameTime = level.getGameTime();
            long lastTick = lastTrailBloodTick.getOrDefault(entity.getUUID(), Long.MIN_VALUE);
            if (gameTime - lastTick < 4L) {
                return;
            }
            var bounds = rig.physicsBounds();
            Vec3 probeStart = new Vec3(bounds.getCenter().x, bounds.minY + 0.08D, bounds.getCenter().z);
            Vec3 probeEnd = probeStart.add(0.0D, -0.40D, 0.0D);
            BlockHitResult blockHit = level.clip(new ClipContext(probeStart, probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            if (blockHit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            float size = 0.12F + level.random.nextFloat() * 0.10F;
            int lifetimeTicks = 20 * (28 + level.random.nextInt(30));
            BloodEffects.spawnGroundTrailBlood(level, blockHit, size, lifetimeTicks);
            lastTrailBloodTick.put(entity.getUUID(), gameTime);
        }

        private void maybeSpawnHitBleeding(DetachedBodyPartEntity entity, DetachedBodyPartRig rig) {
            if (entity.hitBleedTicks() <= 0) {
                return;
            }
            var bounds = rig.physicsBounds();
            Vec3 source = new Vec3(bounds.getCenter().x, Math.max(bounds.minY + 0.05D, bounds.getCenter().y), bounds.getCenter().z)
                    .add((level.random.nextDouble() - 0.5D) * 0.08D, level.random.nextDouble() * 0.05D, (level.random.nextDouble() - 0.5D) * 0.08D);
            if (entity.hitBleedTicks() % 2 == 0) {
                BloodEffects.spawnBleedingDrip(level, source, entity.hitBleedIntensity() * 1.35F);
            }
            if (entity.hitBleedTicks() % 6 != 0) {
                return;
            }
            Vec3 probeEnd = source.add(0.0D, -1.10D, 0.0D);
            BlockHitResult blockHit = level.clip(new ClipContext(source, probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            if (blockHit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            float size = 0.12F + level.random.nextFloat() * 0.08F + Math.min(0.10F, entity.hitBleedIntensity() * 0.008F);
            int lifetimeTicks = 20 * (20 + level.random.nextInt(26));
            BloodEffects.spawnGroundTrailBlood(level, blockHit, size, lifetimeTicks);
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

        private void destroy() {
            for (DetachedBodyPartRig rig : rigs.values()) {
                rig.destroy();
            }
            rigs.clear();
            entities.clear();
            lastLandingBloodTick.clear();
            lastTrailBloodTick.clear();
            deferredUntracks.clear();
            physicsWorld.destroy();
        }
    }
}
