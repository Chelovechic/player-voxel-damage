package com.entitydamage.entitydamage.network;

import com.entitydamage.entitydamage.common.VoxelDamageManager;
import com.entitydamage.entitydamage.common.VoxelDamageState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public final class SyncPlayerDamagePacket {
    private final UUID playerId;
    private final CompoundTag stateTag;

    public SyncPlayerDamagePacket(UUID playerId, CompoundTag stateTag) {
        this.playerId = playerId;
        this.stateTag = stateTag;
    }

    public static void encode(SyncPlayerDamagePacket packet, FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.playerId);
        buffer.writeNbt(packet.stateTag);
    }

    public static SyncPlayerDamagePacket decode(FriendlyByteBuf buffer) {
        return new SyncPlayerDamagePacket(buffer.readUUID(), buffer.readNbt());
    }

    public static void handle(SyncPlayerDamagePacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
            context.enqueueWork(() -> VoxelDamageManager.setClientState(packet.playerId, VoxelDamageState.load(packet.stateTag)));
        }
        context.setPacketHandled(true);
    }
}
