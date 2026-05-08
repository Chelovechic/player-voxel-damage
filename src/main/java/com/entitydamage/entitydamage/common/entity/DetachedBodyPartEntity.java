package com.entitydamage.entitydamage.common.entity;

import com.entitydamage.entitydamage.common.DamageEventTracker;
import com.entitydamage.entitydamage.common.DamageImpactProfiles;
import com.entitydamage.entitydamage.common.RagdollHitResolver;
import com.entitydamage.entitydamage.common.ServerDetachedPartManager;
import com.entitydamage.entitydamage.common.TaczCompat;
import com.entitydamage.entitydamage.common.BloodEffects;
import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelDamageManager;
import com.entitydamage.entitydamage.common.VoxelDamageState;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PacketDistributor;

import java.util.UUID;

public class DetachedBodyPartEntity extends Entity implements IEntityAdditionalSpawnData, PoseDamageTargetEntity {
    private static final int MIN_LIFETIME_TICKS = 20 * 60 * 5;
    private static final int HIT_BLEED_TRAIL_TICKS = 80;
    private UUID playerId;
    private byte modelPartsMask;
    private VoxelBodyPart part = VoxelBodyPart.RIGHT_ARM;
    private Vec3 initialVelocity = Vec3.ZERO;
    private VoxelPoseSnapshot poseSnapshot;
    private VoxelPoseSnapshot previousClientPoseSnapshot;
    private int corpseAge;
    private int groundBloodTrailTicks;
    private int hitBleedTicks;
    private float hitBleedIntensity;

    public DetachedBodyPartEntity(EntityType<? extends DetachedBodyPartEntity> type, net.minecraft.world.level.Level level) {
        super(type, level);
        this.noPhysics = true;
        // Allow frustum culling to avoid rendering distant corpse parts.
        this.noCulling = false;
    }

    public void bindFrom(PlayerRagdollEntity source, VoxelBodyPart part, Vec3 launchVelocity, int groundBloodTrailTicks) {
        this.playerId = source.playerId();
        this.modelPartsMask = source.modelPartsMask();
        this.part = part;
        this.initialVelocity = launchVelocity;
        this.groundBloodTrailTicks = Math.max(0, groundBloodTrailTicks);
        this.poseSnapshot = singlePartSnapshot(source.poseSnapshot(), part);
        this.previousClientPoseSnapshot = this.poseSnapshot;
        this.setPos(source.position());
        this.xOld = getX();
        this.yOld = getY();
        this.zOld = getZ();
        this.setDeltaMovement(launchVelocity);
        VoxelDamageManager.copyServerState(source.getUUID(), getUUID());
        updateBoundsFromPose();
    }

    public UUID playerId() {
        return playerId != null ? playerId : getUUID();
    }

    public byte modelPartsMask() {
        return modelPartsMask;
    }

    public VoxelBodyPart bodyPart() {
        return part;
    }

    public Vec3 initialVelocity() {
        return initialVelocity;
    }

    public int groundBloodTrailTicks() {
        return groundBloodTrailTicks;
    }

    public int hitBleedTicks() {
        return hitBleedTicks;
    }

    public float hitBleedIntensity() {
        return hitBleedIntensity;
    }

    @Override
    public UUID damageStateId() {
        return getUUID();
    }

    @Override
    public VoxelPoseSnapshot poseSnapshot() {
        return poseSnapshot;
    }

    public VoxelPoseSnapshot interpolatedPose(float partialTick) {
        if (!level().isClientSide()) {
            return poseSnapshot;
        }
        return VoxelPoseSnapshot.interpolate(previousClientPoseSnapshot, poseSnapshot, partialTick);
    }

    @Override
    public Vec3 modelBasePosition() {
        return position();
    }

    @Override
    public boolean isPartVisible(VoxelBodyPart candidate) {
        return candidate == part;
    }

    @Override
    public AABB fallbackBounds() {
        return getBoundingBox();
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

    @Override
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
        if (groundBloodTrailTicks > 0) {
            groundBloodTrailTicks--;
        }
        if (corpseAge >= MIN_LIFETIME_TICKS) {
            discard();
            return;
        }
        if (hitBleedTicks > 0) {
            hitBleedTicks--;
            if (hitBleedTicks == 0) {
                hitBleedIntensity = 0.0F;
            }
        }
        ServerDetachedPartManager.track(this);
        updateBoundsFromPose();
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
        startHitBleeding(amount);
        boolean meleeHit = direct instanceof LivingEntity && !(direct instanceof Projectile);
        float impulseAmount = directExplosiveHit
                ? Math.max(amount * 1.25F, 9.0F)
                : (meleeHit ? Math.max(2.4F, amount * 0.75F) : Math.max(1.6F, amount * 0.35F));
        ServerDetachedPartManager.applyImpactImpulse(this, hit.worldHitPos(), impactVelocity(direct, source, hit.worldHitPos()), impulseAmount);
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
            ServerDetachedPartManager.untrack(this);
            VoxelDamageManager.removeServerState(getUUID());
        }
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("PlayerId")) {
            playerId = tag.getUUID("PlayerId");
        }
        modelPartsMask = tag.getByte("ModelParts");
        part = VoxelBodyPart.valueOf(tag.getString("Part"));
        initialVelocity = new Vec3(tag.getDouble("VelX"), tag.getDouble("VelY"), tag.getDouble("VelZ"));
        corpseAge = tag.getInt("CorpseAge");
        groundBloodTrailTicks = tag.getInt("GroundBloodTrailTicks");
        hitBleedTicks = tag.getInt("HitBleedTicks");
        hitBleedIntensity = tag.getFloat("HitBleedIntensity");
        poseSnapshot = VoxelPoseSnapshotCodec.load(tag.getCompound("Pose"));
        VoxelDamageManager.setServerState(getUUID(), VoxelDamageState.load(tag.getCompound("Damage")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (playerId != null) {
            tag.putUUID("PlayerId", playerId);
        }
        tag.putByte("ModelParts", modelPartsMask);
        tag.putString("Part", part.name());
        tag.putDouble("VelX", initialVelocity.x);
        tag.putDouble("VelY", initialVelocity.y);
        tag.putDouble("VelZ", initialVelocity.z);
        tag.putInt("CorpseAge", corpseAge);
        tag.putInt("GroundBloodTrailTicks", groundBloodTrailTicks);
        tag.putInt("HitBleedTicks", hitBleedTicks);
        tag.putFloat("HitBleedIntensity", hitBleedIntensity);
        tag.put("Pose", VoxelPoseSnapshotCodec.save(poseSnapshot));
        tag.put("Damage", VoxelDamageManager.serverState(getUUID()).save());
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeUUID(playerId());
        buffer.writeByte(modelPartsMask);
        buffer.writeEnum(part);
        buffer.writeDouble(initialVelocity.x);
        buffer.writeDouble(initialVelocity.y);
        buffer.writeDouble(initialVelocity.z);
        buffer.writeVarInt(groundBloodTrailTicks);
        VoxelPoseSnapshotCodec.write(buffer, poseSnapshot);
        buffer.writeNbt(VoxelDamageManager.serverState(getUUID()).save());
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        playerId = buffer.readUUID();
        modelPartsMask = buffer.readByte();
        part = buffer.readEnum(VoxelBodyPart.class);
        initialVelocity = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        groundBloodTrailTicks = buffer.readVarInt();
        poseSnapshot = VoxelPoseSnapshotCodec.read(buffer);
        previousClientPoseSnapshot = poseSnapshot;
        VoxelDamageManager.setClientState(getUUID(), VoxelDamageState.load(buffer.readNbt()));
        updateBoundsFromPose();
    }

    private void updateBoundsFromPose() {
        if (poseSnapshot == null) {
            return;
        }
        setBoundingBox(RagdollHitResolver.worldBounds(this).inflate(0.02D));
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

    private static VoxelPoseSnapshot singlePartSnapshot(VoxelPoseSnapshot source, VoxelBodyPart part) {
        if (source == null) {
            return null;
        }
        VoxelPoseSnapshot.PartData[] parts = new VoxelPoseSnapshot.PartData[VoxelBodyPart.values().length];
        parts[part.ordinal()] = source.part(part);
        return new VoxelPoseSnapshot(source.bodyYawDegrees(), parts);
    }

    private void startHitBleeding(float amount) {
        hitBleedTicks = HIT_BLEED_TRAIL_TICKS;
        float targetIntensity = Mth.clamp(2.0F + amount * 0.5F, 2.2F, 8.5F);
        hitBleedIntensity = Math.max(hitBleedIntensity * 0.75F, targetIntensity);
    }

    private static Vec3 impactVelocity(Entity direct, DamageSource source, Vec3 hitPos) {
        if (direct != null) {
            Vec3 movement = direct.getDeltaMovement();
            if (movement.lengthSqr() > 1.0E-6D) {
                return movement;
            }
            if (direct instanceof LivingEntity living) {
                return living.getLookAngle().scale(0.75D).add(living.getDeltaMovement().scale(0.35D));
            }
        }
        Vec3 sourcePos = source.getSourcePosition();
        if (sourcePos != null) {
            Vec3 radial = hitPos.subtract(sourcePos);
            if (radial.lengthSqr() > 1.0E-6D) {
                return radial.normalize().scale(0.90D);
            }
        }
        return new Vec3(0.0D, 0.0D, 0.45D);
    }
}
