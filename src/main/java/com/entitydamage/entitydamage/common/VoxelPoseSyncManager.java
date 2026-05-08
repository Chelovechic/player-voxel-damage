package com.entitydamage.entitydamage.common;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VoxelPoseSyncManager {
    private static final long MAX_SERVER_POSE_AGE_TICKS = 2L;
    private static final long MAX_CLIENT_POSE_AGE_TICKS = 3L;
    private static final Map<UUID, StoredBodyPose> SERVER_POSES = new ConcurrentHashMap<>();
    private static final Map<UUID, StoredClientPose> CLIENT_POSES = new ConcurrentHashMap<>();

    private VoxelPoseSyncManager() {
    }

    public static void setServerPose(UUID playerId, VoxelPoseHelper.BodyPose pose, long gameTime) {
        SERVER_POSES.put(playerId, new StoredBodyPose(pose, gameTime));
    }

    public static VoxelPoseHelper.BodyPose serverPose(UUID playerId, long gameTime) {
        return getServerPose(playerId, gameTime, MAX_SERVER_POSE_AGE_TICKS);
    }

    public static void setClientPose(UUID playerId, VoxelPoseSnapshot snapshot, long gameTime) {
        CLIENT_POSES.put(playerId, new StoredClientPose(snapshot, gameTime));
    }

    public static VoxelPoseSnapshot clientPose(UUID playerId, long gameTime) {
        StoredClientPose storedPose = CLIENT_POSES.get(playerId);
        if (storedPose == null) {
            return null;
        }
        if (gameTime - storedPose.gameTime > MAX_CLIENT_POSE_AGE_TICKS) {
            CLIENT_POSES.remove(playerId);
            return null;
        }
        return storedPose.snapshot;
    }

    public static void removeServerPose(UUID playerId) {
        SERVER_POSES.remove(playerId);
    }

    public static void removeClientPose(UUID playerId) {
        CLIENT_POSES.remove(playerId);
    }

    public static void clearClientPoses() {
        CLIENT_POSES.clear();
    }

    private static VoxelPoseHelper.BodyPose getServerPose(UUID playerId, long gameTime, long maxAgeTicks) {
        StoredBodyPose storedPose = SERVER_POSES.get(playerId);
        if (storedPose == null) {
            return null;
        }
        if (gameTime - storedPose.gameTime > maxAgeTicks) {
            SERVER_POSES.remove(playerId);
            return null;
        }
        return storedPose.pose;
    }

    private record StoredBodyPose(VoxelPoseHelper.BodyPose pose, long gameTime) {
    }

    private record StoredClientPose(VoxelPoseSnapshot snapshot, long gameTime) {
    }
}
