package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.common.entity.BloodDecalEntity;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class BloodEffects {
    private static final double DECAL_CLUSTER_RADIUS = 0.34D;
    private static final double DECAL_DUPLICATE_DISTANCE_SQ = 0.018D;
    private static final int MAX_DECALS_PER_CLUSTER = 4;

    private BloodEffects() {
    }

    public static void spawnImpactBlood(ServerLevel level, Vec3 hitPos, Vec3 velocity, float amount) {
        Vec3 direction = velocity.lengthSqr() > 1.0E-6D ? velocity.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        int particleCount = Mth.clamp(4 + Mth.floor(amount * 0.9F), 4, 14);
        double spread = 0.02D + Math.min(0.08D, amount * 0.004D);
        level.sendParticles(ModParticles.BLOOD_DROP.get(), hitPos.x, hitPos.y, hitPos.z, particleCount,
                -direction.x * spread, Math.max(0.02D, -direction.y * spread + 0.02D), -direction.z * spread, 0.18D + Math.min(0.20D, amount * 0.01D));

        int decalCount = amount >= 10.0F ? 3 : 2;
        for (int i = 0; i < decalCount; i++) {
            if (level.random.nextFloat() > 0.5F) {
                continue;
            }
            Vec3 tangent = randomPlaneVector(level, direction);
            Vec3 jitter = tangent.scale((level.random.nextDouble() - 0.5D) * 0.58D)
                    .add(new Vec3((level.random.nextDouble() - 0.5D) * 0.22D, (level.random.nextDouble() - 0.5D) * 0.12D, (level.random.nextDouble() - 0.5D) * 0.22D));
            trySpawnDecal(level, hitPos.add(jitter), direction.scale(-1.0D).add(tangent.scale((level.random.nextDouble() - 0.5D) * 0.35D)), 0.14F + level.random.nextFloat() * 0.16F, 20 * (30 + level.random.nextInt(40)));
        }
    }

    public static void spawnExplosionBlood(ServerLevel level, Vec3 hitPos, Vec3 velocity, float amount) {
        Vec3 direction = velocity.lengthSqr() > 1.0E-6D ? velocity.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        int particleCount = Mth.clamp(18 + Mth.floor(amount * 1.8F), 18, 58);
        double spread = 0.16D + Math.min(0.40D, amount * 0.02D);
        level.sendParticles(
                ModParticles.BLOOD_DROP.get(),
                hitPos.x,
                hitPos.y,
                hitPos.z,
                particleCount,
                spread,
                Math.max(0.16D, spread * 0.6D),
                spread,
                0.22D + Math.min(0.42D, amount * 0.015D)
        );

        int decalCount = Mth.clamp(5 + Mth.floor(amount * 0.25F), 5, 12);
        for (int i = 0; i < decalCount; i++) {
            Vec3 spray = randomExplosionVector(level, direction);
            Vec3 anchor = hitPos.add(spray.scale(0.22D + level.random.nextDouble() * 0.72D));
            trySpawnDecal(level, anchor, spray.scale(-1.0D), 0.18F + level.random.nextFloat() * 0.24F, 20 * (45 + level.random.nextInt(55)));
        }
    }

    public static void spawnBleedingDrip(ServerLevel level, Vec3 hitPos, float amount) {
        int particleCount = Mth.clamp(1 + Mth.floor(amount * 0.35F), 2, 5);
        double spread = 0.018D + Math.min(0.045D, amount * 0.003D);
        level.sendParticles(
                ModParticles.BLOOD_DROP.get(),
                hitPos.x,
                hitPos.y,
                hitPos.z,
                particleCount,
                spread,
                0.03D,
                spread,
                0.03D + Math.min(0.05D, amount * 0.0035D)
        );
    }

    public static void spawnFallBlood(ServerLevel level, Vec3 hitPos, double impactSpeed) {
        float amount = (float) Math.max(1.0D, impactSpeed * 1.5D);
        level.sendParticles(ModParticles.BLOOD_DROP.get(), hitPos.x, hitPos.y, hitPos.z, 4 + (int) Math.min(8.0D, impactSpeed * 2.0D),
                0.04D, 0.02D, 0.04D, 0.06D);
        if (level.random.nextFloat() <= 0.5F) {
            trySpawnDecal(level, hitPos, new Vec3(0.0D, -1.0D, 0.0D), 0.14F + amount * 0.01F, 20 * (25 + level.random.nextInt(35)));
        }
    }

    public static void spawnGroundTrailBlood(ServerLevel level, Vec3 hitPos, float size, int lifetimeTicks) {
        level.sendParticles(ModParticles.BLOOD_DROP.get(), hitPos.x, hitPos.y + 0.02D, hitPos.z, 1 + level.random.nextInt(2),
                0.02D, 0.01D, 0.02D, 0.02D);
        trySpawnDecal(level, hitPos, new Vec3(0.0D, -1.0D, 0.0D), size, lifetimeTicks);
    }

    public static void spawnGroundTrailBlood(ServerLevel level, BlockHitResult hit, float size, int lifetimeTicks) {
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        Vec3 hitPos = hit.getLocation();
        level.sendParticles(
                ModParticles.BLOOD_DROP.get(),
                hitPos.x,
                hitPos.y + 0.02D,
                hitPos.z,
                2 + level.random.nextInt(3),
                0.03D,
                0.015D,
                0.03D,
                0.03D
        );
        spawnDecalOnSurface(level, hit, size, lifetimeTicks);
    }

    public static void trySpawnDecal(ServerLevel level, Vec3 nearPos, Vec3 towardSurface, float size, int lifetimeTicks) {
        Vec3 direction = towardSurface.lengthSqr() > 1.0E-6D ? towardSurface.normalize() : new Vec3(0.0D, -1.0D, 0.0D);
        BlockHitResult hit = level.clip(new ClipContext(
                nearPos.add(direction.scale(0.04D)),
                nearPos.add(direction.scale(0.75D)),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                null
        ));
        if (hit.getType() == HitResult.Type.MISS) {
            hit = level.clip(new ClipContext(
                    nearPos.add(0.0D, 0.1D, 0.0D),
                    nearPos.add(0.0D, -0.9D, 0.0D),
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    null
            ));
        }
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        spawnDecalOnSurface(level, hit, size, lifetimeTicks);
    }

    private static void spawnDecalOnSurface(ServerLevel level, BlockHitResult hit, float size, int lifetimeTicks) {
        BloodDecalEntity decal = ModEntities.BLOOD_DECAL.get().create(level);
        if (decal == null) {
            return;
        }
        Direction face = hit.getDirection();
        Vec3 placePos = hit.getLocation().add(face.getStepX() * 0.01D, face.getStepY() * 0.01D, face.getStepZ() * 0.01D);
        if (isDecalClusterSaturated(level, placePos, face)) {
            return;
        }
        float sizeX = size * (0.72F + level.random.nextFloat() * 0.75F);
        float sizeZ = size * (0.72F + level.random.nextFloat() * 0.75F);
        float rotation = level.random.nextFloat() * 360.0F;
        float shade = 0.88F + level.random.nextFloat() * 0.22F;
        float alpha = 0.86F + level.random.nextFloat() * 0.14F;
        decal.bind(face, sizeX, sizeZ, lifetimeTicks, rotation, shade, alpha);
        decal.setPos(placePos);
        level.addFreshEntity(decal);
    }

    private static boolean isDecalClusterSaturated(ServerLevel level, Vec3 placePos, Direction face) {
        AABB searchBox = AABB.ofSize(placePos, DECAL_CLUSTER_RADIUS * 2.0D, DECAL_CLUSTER_RADIUS * 2.0D, DECAL_CLUSTER_RADIUS * 2.0D);
        int nearby = 0;
        for (BloodDecalEntity existing : level.getEntitiesOfClass(BloodDecalEntity.class, searchBox)) {
            if (existing.face() != face) {
                continue;
            }
            if (existing.position().distanceToSqr(placePos) <= DECAL_DUPLICATE_DISTANCE_SQ) {
                return true;
            }
            nearby++;
            if (nearby >= MAX_DECALS_PER_CLUSTER) {
                return true;
            }
        }
        return false;
    }

    private static Vec3 randomExplosionVector(ServerLevel level, Vec3 preferred) {
        Vec3 base = preferred.lengthSqr() > 1.0E-6D ? preferred.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 random = new Vec3(
                level.random.nextDouble() - 0.5D,
                level.random.nextDouble() * 0.8D,
                level.random.nextDouble() - 0.5D
        );
        Vec3 combined = base.scale(0.45D).add(random);
        return combined.lengthSqr() > 1.0E-6D ? combined.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
    }

    private static Vec3 randomPlaneVector(ServerLevel level, Vec3 normal) {
        Vec3 axis = Math.abs(normal.y) > 0.8D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 tangent = normal.cross(axis);
        if (tangent.lengthSqr() < 1.0E-6D) {
            tangent = new Vec3(1.0D, 0.0D, 0.0D);
        }
        tangent = tangent.normalize();
        Vec3 bitangent = normal.cross(tangent);
        Vec3 random = tangent.scale(level.random.nextDouble() - 0.5D)
                .add(bitangent.scale(level.random.nextDouble() - 0.5D));
        return random.lengthSqr() > 1.0E-6D ? random.normalize() : tangent;
    }
}
