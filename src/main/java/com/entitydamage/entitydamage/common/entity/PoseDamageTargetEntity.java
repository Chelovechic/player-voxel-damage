package com.entitydamage.entitydamage.common.entity;

import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelPoseSnapshot;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public interface PoseDamageTargetEntity {
    UUID damageStateId();

    VoxelPoseSnapshot poseSnapshot();

    Vec3 modelBasePosition();

    boolean isPartVisible(VoxelBodyPart part);

    AABB fallbackBounds();

    void applyClientPose(VoxelPoseSnapshot snapshot);
}
