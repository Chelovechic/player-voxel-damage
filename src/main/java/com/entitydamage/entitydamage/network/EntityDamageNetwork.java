package com.entitydamage.entitydamage.network;

import com.entitydamage.entitydamage.EntityDamageMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class EntityDamageNetwork {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(EntityDamageMod.MODID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );

    private static boolean registered;

    private EntityDamageNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, SyncPlayerDamagePacket.class, SyncPlayerDamagePacket::encode, SyncPlayerDamagePacket::decode, SyncPlayerDamagePacket::handle);
        CHANNEL.registerMessage(1, SyncRagdollPosePacket.class, SyncRagdollPosePacket::encode, SyncRagdollPosePacket::decode, SyncRagdollPosePacket::handle);
    }
}
