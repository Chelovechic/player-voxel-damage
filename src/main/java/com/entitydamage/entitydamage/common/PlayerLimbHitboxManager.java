package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.common.entity.PlayerLimbHitboxEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = EntityDamageMod.MODID)
public final class PlayerLimbHitboxManager {
    private static final ConcurrentHashMap<UUID, EnumMap<VoxelBodyPart, PlayerLimbHitboxEntity>> HITBOXES = new ConcurrentHashMap<>();

    private PlayerLimbHitboxManager() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide() || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        removeHitboxes(player);
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            removeHitboxes(player);
        }
        if (event.getOriginal() instanceof ServerPlayer original) {
            removeHitboxes(original);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            removeHitboxes(player);
        }
    }

    private static void removeHitboxes(ServerPlayer player) {
        EnumMap<VoxelBodyPart, PlayerLimbHitboxEntity> byPart = HITBOXES.remove(player.getUUID());
        if (byPart == null) {
            return;
        }
        for (PlayerLimbHitboxEntity hitbox : byPart.values()) {
            if (hitbox != null && !hitbox.isRemoved()) {
                hitbox.discard();
            }
        }
    }
}
