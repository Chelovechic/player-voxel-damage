package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EntityDamageMod.MODID)
public final class ServerPoseEvents {
    private ServerPoseEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide() || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        VoxelPoseSyncManager.setServerPose(player.getUUID(), VoxelPoseHelper.captureAuthoritative(player), player.serverLevel().getGameTime());
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            VoxelPoseSyncManager.removeServerPose(player.getUUID());
        }
        if (event.getOriginal() instanceof ServerPlayer original) {
            VoxelPoseSyncManager.removeServerPose(original.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        VoxelPoseSyncManager.removeServerPose(event.getEntity().getUUID());
    }
}
