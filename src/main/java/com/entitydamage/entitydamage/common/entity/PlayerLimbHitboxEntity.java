package com.entitydamage.entitydamage.common.entity;

import com.entitydamage.entitydamage.common.DamageImpactProfiles;
import com.entitydamage.entitydamage.common.TaczCompat;
import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelDamageManager;
import com.entitydamage.entitydamage.common.VoxelHitResolver;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

public class PlayerLimbHitboxEntity extends Entity {
    private UUID ownerId;
    private VoxelBodyPart part = VoxelBodyPart.RIGHT_ARM;

    public PlayerLimbHitboxEntity(EntityType<? extends PlayerLimbHitboxEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public void bind(ServerPlayer owner, VoxelBodyPart part) {
        this.ownerId = owner.getUUID();
        this.part = part;
        refreshFromOwner(owner);
    }

    public void refreshFromOwner(ServerPlayer owner) {
        if (this.ownerId == null) {
            this.ownerId = owner.getUUID();
        }
        AABB bounds = VoxelHitResolver.worldBounds(owner, part).inflate(0.01D);
        Vec3 center = bounds.getCenter();
        this.setPos(center);
        this.xOld = center.x;
        this.yOld = center.y;
        this.zOld = center.z;
        this.setBoundingBox(bounds);
        this.setInvisible(true);
        this.setNoGravity(true);
    }

    public boolean matches(ServerPlayer owner, VoxelBodyPart part) {
        return owner.getUUID().equals(this.ownerId) && this.part == part;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        ServerPlayer owner = getOwnerPlayer();
        if (owner == null || !owner.isAlive() || owner.isRemoved()) {
            this.discard();
            return;
        }
        refreshFromOwner(owner);
    }

    protected void handleProjectileHit(Entity projectile, EntityHitResult result, DamageSource source, float damage) {
        if (this.level().isClientSide() || !TaczCompat.isTaczBullet(projectile)) {
            return;
        }
        ServerPlayer owner = getOwnerPlayer();
        if (owner == null || !owner.isAlive()) {
            return;
        }

        VoxelHitResolver.ResolvedHit hit = VoxelHitResolver.resolve(owner, part, result.getLocation());
        VoxelDamageManager.storePendingHit(owner.getUUID(), projectile.getUUID(), hit, owner.serverLevel().getGameTime(), DamageImpactProfiles.isDirectExplosiveProjectile(projectile));
        TaczCompat.rerouteProjectileHit(projectile, owner, hit.worldHitPos(), hit.part() == VoxelBodyPart.HEAD);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            this.ownerId = tag.getUUID("Owner");
        }
        if (tag.contains("Part")) {
            this.part = VoxelBodyPart.valueOf(tag.getString("Part"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerId != null) {
            tag.putUUID("Owner", ownerId);
        }
        tag.putString("Part", part.name());
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return true;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    private ServerPlayer getOwnerPlayer() {
        return ownerId != null && this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel
                ? (ServerPlayer) serverLevel.getPlayerByUUID(ownerId)
                : null;
    }
}
