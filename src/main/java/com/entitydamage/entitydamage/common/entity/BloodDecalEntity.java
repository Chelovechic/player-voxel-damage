package com.entitydamage.entitydamage.common.entity;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;

public class BloodDecalEntity extends Entity implements IEntityAdditionalSpawnData {
    private Direction face = Direction.UP;
    private float sizeX = 0.22F;
    private float sizeZ = 0.22F;
    private int lifetime = 20 * 45;
    private int age;
    private float rotationDegrees;
    private float shade = 1.0F;
    private float alpha = 0.88F;

    public BloodDecalEntity(EntityType<? extends BloodDecalEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public void bind(Direction face, float size, int lifetime) {
        bind(face, size, size, lifetime, 0.0F, 1.0F, 0.88F);
    }

    public void bind(Direction face, float sizeX, float sizeZ, int lifetime, float rotationDegrees, float shade, float alpha) {
        this.face = face;
        this.sizeX = sizeX;
        this.sizeZ = sizeZ;
        this.lifetime = lifetime;
        this.rotationDegrees = rotationDegrees;
        this.shade = shade;
        this.alpha = alpha;
    }

    public Direction face() {
        return face;
    }

    public float size() {
        return Math.max(sizeX, sizeZ);
    }

    public float sizeX() {
        return sizeX;
    }

    public float sizeZ() {
        return sizeZ;
    }

    public float rotationDegrees() {
        return rotationDegrees;
    }

    public float shade() {
        return shade;
    }

    public float alpha() {
        return alpha;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            age++;
            if (age >= lifetime || !hasSupport()) {
                discard();
            }
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        face = Direction.from3DDataValue(tag.getInt("Face"));
        sizeX = tag.contains("SizeX") ? tag.getFloat("SizeX") : tag.getFloat("Size");
        sizeZ = tag.contains("SizeZ") ? tag.getFloat("SizeZ") : sizeX;
        lifetime = tag.getInt("Lifetime");
        age = tag.getInt("Age");
        rotationDegrees = tag.getFloat("Rotation");
        shade = tag.contains("Shade") ? tag.getFloat("Shade") : 1.0F;
        alpha = tag.contains("Alpha") ? tag.getFloat("Alpha") : 0.88F;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Face", face.get3DDataValue());
        tag.putFloat("SizeX", sizeX);
        tag.putFloat("SizeZ", sizeZ);
        tag.putInt("Lifetime", lifetime);
        tag.putInt("Age", age);
        tag.putFloat("Rotation", rotationDegrees);
        tag.putFloat("Shade", shade);
        tag.putFloat("Alpha", alpha);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeEnum(face);
        buffer.writeFloat(sizeX);
        buffer.writeFloat(sizeZ);
        buffer.writeVarInt(lifetime);
        buffer.writeFloat(rotationDegrees);
        buffer.writeFloat(shade);
        buffer.writeFloat(alpha);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        face = buffer.readEnum(Direction.class);
        sizeX = buffer.readFloat();
        sizeZ = buffer.readFloat();
        lifetime = buffer.readVarInt();
        rotationDegrees = buffer.readFloat();
        shade = buffer.readFloat();
        alpha = buffer.readFloat();
    }

    private boolean hasSupport() {
        BlockPos supportPos = BlockPos.containing(
                getX() - face.getStepX() * 0.08D,
                getY() - face.getStepY() * 0.08D,
                getZ() - face.getStepZ() * 0.08D
        );
        return !level().getBlockState(supportPos).getCollisionShape(level(), supportPos).isEmpty();
    }
}
