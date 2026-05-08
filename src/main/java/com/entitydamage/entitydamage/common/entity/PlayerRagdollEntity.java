package com.entitydamage.entitydamage.common.entity;

import com.entitydamage.entitydamage.common.RagdollHitResolver;
import com.entitydamage.entitydamage.common.ServerRagdollManager;
import com.entitydamage.entitydamage.common.TaczCompat;
import com.entitydamage.entitydamage.common.DamageEventTracker;
import com.entitydamage.entitydamage.common.DamageImpactProfiles;
import com.entitydamage.entitydamage.common.BloodEffects;
import com.entitydamage.entitydamage.common.VoxelDamageManager;
import com.entitydamage.entitydamage.common.VoxelDamageState;
import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelHitResolver;
import com.entitydamage.entitydamage.common.VoxelPoseSnapshot;
import com.entitydamage.entitydamage.common.VoxelPoseSnapshotCodec;
import com.entitydamage.entitydamage.network.EntityDamageNetwork;
import com.entitydamage.entitydamage.network.SyncRagdollPosePacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PacketDistributor;

import java.util.UUID;

public class PlayerRagdollEntity extends Entity implements IEntityAdditionalSpawnData, PoseDamageTargetEntity {
    private static final int MIN_LIFETIME_TICKS = 20 * 60 * 5;
    private static final EntityDataAccessor<Integer> HIDDEN_PARTS = SynchedEntityData.defineId(PlayerRagdollEntity.class, EntityDataSerializers.INT);
    private UUID playerId;
    private byte modelPartsMask;
    private float initialBodyYawDegrees;
    private boolean initialCrouching;
    private Vec3 initialVelocity = Vec3.ZERO;
    private VoxelPoseSnapshot poseSnapshot;
    private VoxelPoseSnapshot previousClientPoseSnapshot;
    private int corpseAge;
    private int hiddenPartsMask;

    public PlayerRagdollEntity(EntityType<? extends PlayerRagdollEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        // Keep normal frustum culling enabled; otherwise corpses behind the camera still render.
        this.noCulling = false;
    }

    public void bind(ServerPlayer player) {
        this.playerId = player.getUUID();
        this.modelPartsMask = collectModelParts(player);
        this.initialBodyYawDegrees = player.yBodyRot;
        this.initialCrouching = player.isCrouching();
        this.initialVelocity = player.getDeltaMovement();
        this.setPos(player.position());
        this.xOld = this.getX();
        this.yOld = this.getY();
        this.zOld = this.getZ();
        this.setDeltaMovement(initialVelocity);
        this.setBoundingBox(new AABB(getX() - 0.4D, getY(), getZ() - 0.4D, getX() + 0.4D, getY() + 1.8D, getZ() + 0.4D));
        VoxelDamageManager.copyServerState(player.getUUID(), this.getUUID());
    }

    public UUID playerId() {
        return playerId != null ? playerId : getUUID();
    }

    @Override
    public UUID damageStateId() {
        return getUUID();
    }

    public byte modelPartsMask() {
        return modelPartsMask;
    }

    public float initialBodyYawDegrees() {
        return initialBodyYawDegrees;
    }

    public boolean initialCrouching() {
        return initialCrouching;
    }

    public Vec3 initialVelocity() {
        return initialVelocity;
    }

    public VoxelPoseSnapshot poseSnapshot() {
        return poseSnapshot;
    }

    @Override
    public Vec3 modelBasePosition() {
        return position();
    }

    @Override
    public boolean isPartVisible(VoxelBodyPart part) {
        return ((hiddenPartsMask() & (1 << part.ordinal())) == 0);
    }

    @Override
    public AABB fallbackBounds() {
        return getBoundingBox();
    }

    public int hiddenPartsMask() {
        return level().isClientSide() ? entityData.get(HIDDEN_PARTS) : hiddenPartsMask;
    }

    public void hidePart(VoxelBodyPart part) {
        hideParts(1 << part.ordinal());
    }

    public void hideParts(int mask) {
        this.hiddenPartsMask |= mask;
        this.entityData.set(HIDDEN_PARTS, this.hiddenPartsMask);
    }

    public VoxelPoseSnapshot interpolatedPose(float partialTick) {
        if (!level().isClientSide()) {
            return poseSnapshot;
        }
        return VoxelPoseSnapshot.interpolate(previousClientPoseSnapshot, poseSnapshot, partialTick);
    }

    public void applyServerPose(VoxelPoseSnapshot snapshot, Vec3 syncPos, Vec3 syncVelocity) {
        if (snapshot == null) {
            return;
        }
        this.poseSnapshot = snapshot;
        this.setPos(syncPos);
        this.xOld = syncPos.x;
        this.yOld = syncPos.y;
        this.zOld = syncPos.z;
        this.setDeltaMovement(syncVelocity);
        updateBoundsFromPose();
    }

    public void applyClientPose(VoxelPoseSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        this.previousClientPoseSnapshot = this.poseSnapshot != null ? this.poseSnapshot : snapshot;
        this.poseSnapshot = snapshot;
        updateBoundsFromPose();
    }

    public void syncPoseToTracking() {
        if (!(level() instanceof ServerLevel) || poseSnapshot == null) {
            return;
        }
        EntityDamageNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> this), new SyncRagdollPosePacket(getId(), poseSnapshot));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            if (poseSnapshot != null) {
                updateBoundsFromPose();
            }
            return;
        }

        corpseAge++;
        if (corpseAge >= MIN_LIFETIME_TICKS) {
            discard();
            return;
        }
        ServerRagdollManager.track(this);
        if (poseSnapshot != null) {
            updateBoundsFromPose();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide()) {
            return true;
        }
        Entity direct = source.getDirectEntity();
        boolean latestExplosiveProjectile = direct == null && VoxelDamageManager.latestPendingHitWasExplosiveProjectile(getUUID(), level().getGameTime());
        boolean directExplosiveProjectile = latestExplosiveProjectile || DamageImpactProfiles.isDirectExplosiveProjectile(source, direct);
        VoxelHitResolver.ResolvedHit hit = direct != null
                ? VoxelDamageManager.consumePendingHit(getUUID(), direct.getUUID())
                : VoxelDamageManager.consumeLatestPendingHit(getUUID(), level().getGameTime());
        if (hit == null) {
            hit = resolveFallbackHit(direct, source);
        }
        if (hit == null) {
            return false;
        }

        VoxelDamageState state = VoxelDamageManager.serverState(getUUID());
        boolean directExplosiveHit = directExplosiveProjectile && source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION);
        boolean changed = directExplosiveHit
                ? DamageImpactProfiles.applyDirectExplosiveImpact(state, hit, amount)
                : state.applyImpact(
                hit.part(),
                hit.voxelX(),
                hit.voxelY(),
                hit.voxelZ(),
                hit.stepX(),
                hit.stepY(),
                hit.stepZ(),
                hit.material(),
                DamageImpactProfiles.fromSource(source, direct, amount, true)
        );
        DamageEventTracker.recordDamage(getUUID(), level().getGameTime(), source, amount, 20.0F, hit, directExplosiveProjectile);
        if (changed) {
            VoxelDamageManager.syncTracking(this, getUUID());
        }
        if (level() instanceof ServerLevel serverLevel) {
            if (directExplosiveHit) {
                BloodEffects.spawnExplosionBlood(serverLevel, hit.worldHitPos(), impactVelocity(direct, source, hit.worldHitPos()), amount);
            } else {
                BloodEffects.spawnImpactBlood(serverLevel, hit.worldHitPos(), impactVelocity(direct, source, hit.worldHitPos()), amount);
            }
        }
        int recentHits = DamageEventTracker.recentPartHits(getUUID(), hit.part(), level().getGameTime());
        if (directExplosiveHit) {
            ServerRagdollManager.detachNow(this, fullDetachMask(), hit.worldHitPos(), 1.28D, 60);
        } else if (hit.part() != VoxelBodyPart.BODY && isPartVisible(hit.part()) && recentHits > 5) {
            ServerRagdollManager.scheduleDetach(this, 1 << hit.part().ordinal(), hit.worldHitPos(), 0.34D);
        }
        boolean meleeHit = direct instanceof LivingEntity && !(direct instanceof Projectile);
        float impulseAmount = directExplosiveHit
                ? Math.max(amount * 1.50F, 12.0F)
                : (meleeHit ? Math.max(2.8F, amount * 0.80F) : Math.max(1.8F, amount * 0.35F));
        ServerRagdollManager.applyImpactImpulse(this, hit.worldHitPos(), impactVelocity(direct, source, hit.worldHitPos()), impulseAmount, meleeHit);
        return true;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (level().isClientSide()) {
            VoxelDamageManager.removeClientState(getUUID());
        } else {
            ServerRagdollManager.untrack(this);
            VoxelDamageManager.removeServerState(getUUID());
        }
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(HIDDEN_PARTS, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("PlayerId")) {
            playerId = tag.getUUID("PlayerId");
        }
        modelPartsMask = tag.getByte("ModelParts");
        hiddenPartsMask = tag.getInt("HiddenParts");
        this.entityData.set(HIDDEN_PARTS, hiddenPartsMask);
        initialBodyYawDegrees = tag.getFloat("BodyYaw");
        initialCrouching = tag.getBoolean("Crouching");
        initialVelocity = new Vec3(tag.getDouble("VelX"), tag.getDouble("VelY"), tag.getDouble("VelZ"));
        corpseAge = tag.getInt("CorpseAge");
        poseSnapshot = VoxelPoseSnapshotCodec.load(tag.getCompound("Pose"));
        VoxelDamageManager.setServerState(getUUID(), VoxelDamageState.load(tag.getCompound("Damage")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (playerId != null) {
            tag.putUUID("PlayerId", playerId);
        }
        tag.putByte("ModelParts", modelPartsMask);
        tag.putInt("HiddenParts", hiddenPartsMask);
        tag.putFloat("BodyYaw", initialBodyYawDegrees);
        tag.putBoolean("Crouching", initialCrouching);
        tag.putDouble("VelX", initialVelocity.x);
        tag.putDouble("VelY", initialVelocity.y);
        tag.putDouble("VelZ", initialVelocity.z);
        tag.putInt("CorpseAge", corpseAge);
        tag.put("Pose", VoxelPoseSnapshotCodec.save(poseSnapshot));
        tag.put("Damage", VoxelDamageManager.serverState(getUUID()).save());
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeUUID(playerId());
        buffer.writeByte(modelPartsMask);
        buffer.writeVarInt(hiddenPartsMask);
        buffer.writeFloat(initialBodyYawDegrees);
        buffer.writeBoolean(initialCrouching);
        buffer.writeDouble(initialVelocity.x);
        buffer.writeDouble(initialVelocity.y);
        buffer.writeDouble(initialVelocity.z);
        VoxelPoseSnapshotCodec.write(buffer, poseSnapshot);
        buffer.writeNbt(VoxelDamageManager.serverState(getUUID()).save());
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        playerId = buffer.readUUID();
        modelPartsMask = buffer.readByte();
        hiddenPartsMask = buffer.readVarInt();
        this.entityData.set(HIDDEN_PARTS, hiddenPartsMask);
        initialBodyYawDegrees = buffer.readFloat();
        initialCrouching = buffer.readBoolean();
        initialVelocity = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        poseSnapshot = VoxelPoseSnapshotCodec.read(buffer);
        previousClientPoseSnapshot = poseSnapshot;
        VoxelDamageManager.setClientState(getUUID(), VoxelDamageState.load(buffer.readNbt()));
        updateBoundsFromPose();
    }

    private void updateBoundsFromPose() {
        if (poseSnapshot == null) {
            return;
        }
        AABB bounds = RagdollHitResolver.worldBounds(this).inflate(0.02D);
        setBoundingBox(bounds);
    }

    private VoxelHitResolver.ResolvedHit resolveFallbackHit(Entity direct, DamageSource source) {
        if (TaczCompat.isTaczBullet(direct)) {
            return RagdollHitResolver.resolve(this, direct);
        }
        if (direct instanceof Projectile projectile) {
            Vec3 start = projectile.position();
            Vec3 end = start.add(projectile.getDeltaMovement());
            return RagdollHitResolver.resolve(this, projectile, start, end);
        }
        if (direct instanceof LivingEntity living) {
            Vec3 start = living.getEyePosition();
            Vec3 end = start.add(living.getViewVector(1.0F).scale(6.0D));
            return RagdollHitResolver.resolve(this, living, start, end);
        }
        Vec3 sourcePos = source.getSourcePosition();
        return sourcePos != null ? RagdollHitResolver.resolve(this, sourcePos) : null;
    }

    private static byte collectModelParts(ServerPlayer player) {
        int mask = 0;
        for (PlayerModelPart part : PlayerModelPart.values()) {
            if (player.isModelPartShown(part)) {
                mask |= part.getMask();
            }
        }
        return (byte) mask;
    }

    private static Vec3 impactVelocity(Entity direct, DamageSource source, Vec3 hitPos) {
        if (direct == null) {
            Vec3 sourcePos = source.getSourcePosition();
            if (sourcePos != null) {
                Vec3 radial = hitPos.subtract(sourcePos);
                if (radial.lengthSqr() > 1.0E-6D) {
                    return radial.normalize().scale(0.95D);
                }
            }
            return new Vec3(0.0D, 0.0D, 0.45D);
        }
        Vec3 movement = direct.getDeltaMovement();
        if (movement.lengthSqr() > 1.0E-6D) {
            return movement;
        }
        if (direct instanceof LivingEntity living) {
            return living.getLookAngle().scale(0.75D).add(living.getDeltaMovement().scale(0.35D));
        }
        return new Vec3(0.0D, 0.0D, 0.45D);
    }

    private static int fullDetachMask() {
        int mask = 0;
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            mask |= 1 << part.ordinal();
        }
        return mask;
    }

}
