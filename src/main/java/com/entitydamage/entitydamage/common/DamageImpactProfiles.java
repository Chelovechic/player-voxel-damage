package com.entitydamage.entitydamage.common;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

public final class DamageImpactProfiles {
    private static final double[][] DIRECT_EXPLOSIVE_OFFSETS = {
            {0.0D, 0.0D, 0.0D},
            {1.35D, 0.20D, 0.15D},
            {-1.05D, -0.55D, 0.35D},
            {0.35D, 1.05D, -0.95D},
            {-0.45D, 0.70D, 1.10D},
            {0.55D, -1.15D, -0.30D}
    };

    private DamageImpactProfiles() {
    }

    public static VoxelDamageState.ImpactProfile fromSource(DamageSource source, Entity direct, float amount, boolean ragdoll) {
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            if (isDirectExplosiveProjectile(source, direct)) {
                return directExplosiveProfile(amount);
            }
            return VoxelDamageState.ImpactProfile.explosive(amount, 0.8D + amount * 0.12D, 1.25D + amount * 0.02D, false);
        }
        return VoxelDamageState.ImpactProfile.bullet(amount);
    }

    public static VoxelDamageState.ImpactProfile directExplosiveProfile(float amount) {
        return VoxelDamageState.ImpactProfile.explosive(
                Math.max(amount, 30.0F),
                30.0D + amount * 1.10D,
                28.0D + amount * 0.42D,
                true,
                true
        );
    }

    public static boolean applyDirectExplosiveImpact(VoxelDamageState state, VoxelHitResolver.ResolvedHit hit, float amount) {
        return applyDirectExplosiveImpact(
                state,
                hit.part(),
                hit.voxelX(),
                hit.voxelY(),
                hit.voxelZ(),
                hit.stepX(),
                hit.stepY(),
                hit.stepZ(),
                hit.material(),
                amount
        );
    }

    public static boolean applyDirectExplosiveImpact(
            VoxelDamageState state,
            VoxelBodyPart part,
            double voxelX,
            double voxelY,
            double voxelZ,
            double stepX,
            double stepY,
            double stepZ,
            VoxelHitResolver.HitMaterial material,
            float amount
    ) {
        boolean changed = false;
        double offsetScale = 1.05D + Math.min(2.4D, amount * 0.08D);
        for (int i = 0; i < DIRECT_EXPLOSIVE_OFFSETS.length; i++) {
            double[] offset = DIRECT_EXPLOSIVE_OFFSETS[i];
            double sampleX = clampVoxel(part.sizeX(), voxelX + offset[0] * offsetScale);
            double sampleY = clampVoxel(part.sizeY(), voxelY + offset[1] * offsetScale);
            double sampleZ = clampVoxel(part.sizeZ(), voxelZ + offset[2] * offsetScale);
            int sampleIndex = part.index(
                    Mth.clamp(Mth.floor(sampleX), 0, part.sizeX() - 1),
                    Mth.clamp(Mth.floor(sampleY), 0, part.sizeY() - 1),
                    Mth.clamp(Mth.floor(sampleZ), 0, part.sizeZ() - 1)
            );
            VoxelHitResolver.HitMaterial sampleMaterial = i == 0 ? material : state.materialAt(part, sampleIndex);
            VoxelDamageState.ImpactProfile profile = i == 0
                    ? directExplosiveProfile(amount)
                    : VoxelDamageState.ImpactProfile.explosive(
                    Math.max(amount * (0.82F - i * 0.08F), 10.0F),
                    8.0D + amount * 0.42D,
                    7.5D + amount * 0.18D,
                    true,
                    true
            );
            changed |= state.applyImpact(
                    part,
                    sampleX,
                    sampleY,
                    sampleZ,
                    stepX + offset[0] * 0.18D,
                    stepY + offset[1] * 0.18D,
                    stepZ + offset[2] * 0.18D,
                    sampleMaterial,
                    profile
            );
        }
        return changed;
    }

    public static VoxelDamageState.ImpactProfile fallImpact(double impactSpeed) {
        float pseudoDamage = (float) Math.max(2.0D, impactSpeed * 4.2D);
        return VoxelDamageState.ImpactProfile.blunt(pseudoDamage, Math.max(0.18D, impactSpeed * 0.52D), 0.10D + Math.min(0.22D, impactSpeed * 0.015D));
    }

    public static boolean isDirectExplosiveProjectile(Entity direct) {
        return isExplosiveProjectileEntity(direct);
    }

    public static boolean isDirectExplosiveProjectile(DamageSource source, Entity direct) {
        if (isExplosiveProjectileEntity(direct)) {
            return true;
        }
        return isExplosiveProjectileEntity(source.getEntity());
    }

    private static boolean isExplosiveProjectileEntity(Entity direct) {
        if (direct == null) {
            return false;
        }
        ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType());
        if (key == null) {
            return false;
        }
        String path = key.getPath().toLowerCase();
        return path.contains("rocket") || path.contains("grenade") || path.contains("rpg") || path.contains("m320");
    }

    private static double clampVoxel(int size, double value) {
        return Mth.clamp(value, 0.15D, Math.max(0.15D, size - 0.15D));
    }
}
