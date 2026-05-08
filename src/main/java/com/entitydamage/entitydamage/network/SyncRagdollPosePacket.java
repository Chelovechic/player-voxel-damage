package com.entitydamage.entitydamage.network;

import com.entitydamage.entitydamage.common.VoxelPoseSnapshot;
import com.entitydamage.entitydamage.common.VoxelPoseSnapshotCodec;
import com.entitydamage.entitydamage.common.entity.PoseDamageTargetEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class SyncRagdollPosePacket {
    private final int entityId;
    private final VoxelPoseSnapshot poseSnapshot;

    public SyncRagdollPosePacket(int entityId, VoxelPoseSnapshot poseSnapshot) {
        this.entityId = entityId;
        this.poseSnapshot = poseSnapshot;
    }

    public static void encode(SyncRagdollPosePacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.entityId);
        VoxelPoseSnapshotCodec.write(buffer, packet.poseSnapshot);
    }

    public static SyncRagdollPosePacket decode(FriendlyByteBuf buffer) {
        return new SyncRagdollPosePacket(buffer.readVarInt(), VoxelPoseSnapshotCodec.read(buffer));
    }

    public static void handle(SyncRagdollPosePacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
            context.enqueueWork(() -> {
                if (Minecraft.getInstance().level == null) {
                    return;
                }
                if (Minecraft.getInstance().level.getEntity(packet.entityId) instanceof PoseDamageTargetEntity poseEntity) {
                    poseEntity.applyClientPose(packet.poseSnapshot);
                }
            });
        }
        context.setPacketHandled(true);
    }
}
