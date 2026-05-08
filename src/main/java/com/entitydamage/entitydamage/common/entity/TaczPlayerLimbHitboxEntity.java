package com.entitydamage.entitydamage.common.entity;

import com.tacz.guns.api.entity.ITargetEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

public final class TaczPlayerLimbHitboxEntity extends PlayerLimbHitboxEntity implements ITargetEntity {
    public TaczPlayerLimbHitboxEntity(EntityType<? extends PlayerLimbHitboxEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public void onProjectileHit(Entity projectile, EntityHitResult result, DamageSource source, float damage) {
        handleProjectileHit(projectile, result, source, damage);
    }
}
