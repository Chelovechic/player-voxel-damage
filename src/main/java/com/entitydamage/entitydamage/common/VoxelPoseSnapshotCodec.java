package com.entitydamage.entitydamage.common;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

public final class VoxelPoseSnapshotCodec {
    private VoxelPoseSnapshotCodec() {
    }

    public static void write(FriendlyByteBuf buffer, VoxelPoseSnapshot snapshot) {
        buffer.writeBoolean(snapshot != null);
        if (snapshot == null) {
            return;
        }
        buffer.writeFloat(snapshot.bodyYawDegrees());
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            VoxelPoseSnapshot.PartData partData = snapshot.part(part);
            buffer.writeBoolean(partData != null);
            if (partData == null) {
                continue;
            }
            float[] matrix = partData.matrixCopy();
            for (float value : matrix) {
                buffer.writeFloat(value);
            }
        }
    }

    public static VoxelPoseSnapshot read(FriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return null;
        }
        float bodyYawDegrees = buffer.readFloat();
        VoxelPoseSnapshot.PartData[] parts = new VoxelPoseSnapshot.PartData[VoxelBodyPart.values().length];
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (!buffer.readBoolean()) {
                continue;
            }
            float[] matrix = new float[16];
            for (int i = 0; i < matrix.length; i++) {
                matrix[i] = buffer.readFloat();
            }
            parts[part.ordinal()] = new VoxelPoseSnapshot.PartData(matrix);
        }
        return new VoxelPoseSnapshot(bodyYawDegrees, parts);
    }

    public static CompoundTag save(VoxelPoseSnapshot snapshot) {
        CompoundTag root = new CompoundTag();
        if (snapshot == null) {
            return root;
        }
        root.putFloat("BodyYaw", snapshot.bodyYawDegrees());
        ListTag matrices = new ListTag();
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            VoxelPoseSnapshot.PartData partData = snapshot.part(part);
            CompoundTag entry = new CompoundTag();
            entry.putString("Part", part.name());
            if (partData != null) {
                float[] matrix = partData.matrixCopy();
                int[] raw = new int[matrix.length];
                for (int i = 0; i < matrix.length; i++) {
                    raw[i] = Float.floatToIntBits(matrix[i]);
                }
                entry.putIntArray("Matrix", raw);
            }
            matrices.add(entry);
        }
        root.put("Matrices", matrices);
        return root;
    }

    public static VoxelPoseSnapshot load(CompoundTag root) {
        if (root == null || !root.contains("Matrices", Tag.TAG_LIST)) {
            return null;
        }
        float bodyYawDegrees = root.getFloat("BodyYaw");
        VoxelPoseSnapshot.PartData[] parts = new VoxelPoseSnapshot.PartData[VoxelBodyPart.values().length];
        ListTag matrices = root.getList("Matrices", Tag.TAG_COMPOUND);
        for (int i = 0; i < matrices.size(); i++) {
            CompoundTag entry = matrices.getCompound(i);
            if (!entry.contains("Part") || !entry.contains("Matrix", Tag.TAG_INT_ARRAY)) {
                continue;
            }
            VoxelBodyPart part = VoxelBodyPart.valueOf(entry.getString("Part"));
            int[] raw = entry.getIntArray("Matrix");
            if (raw.length != 16) {
                continue;
            }
            float[] matrix = new float[16];
            for (int j = 0; j < raw.length; j++) {
                matrix[j] = Float.intBitsToFloat(raw[j]);
            }
            parts[part.ordinal()] = new VoxelPoseSnapshot.PartData(matrix);
        }
        return new VoxelPoseSnapshot(bodyYawDegrees, parts);
    }
}
