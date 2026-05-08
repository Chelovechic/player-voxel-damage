package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.network.EntityDamageNetwork;
import com.entitydamage.entitydamage.network.SyncPlayerDamagePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VoxelDamageManager {
    private static final Map<UUID, VoxelDamageState> SERVER_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, VoxelDamageState> CLIENT_STATES = new ConcurrentHashMap<>();
    private static final Map<ImpactKey, Long> RECENT_IMPACTS = new ConcurrentHashMap<>();
    private static final Map<ImpactKey, StoredHit> PENDING_HITS = new ConcurrentHashMap<>();
    private static final Map<UUID, StoredHit> LATEST_PENDING_HITS = new ConcurrentHashMap<>();

    private VoxelDamageManager() {
    }

    public static VoxelDamageState serverState(UUID playerId) {
        return SERVER_STATES.computeIfAbsent(playerId, ignored -> new VoxelDamageState());
    }

    public static VoxelDamageState clientState(UUID playerId) {
        return CLIENT_STATES.computeIfAbsent(playerId, ignored -> new VoxelDamageState());
    }

    public static void setClientState(UUID playerId, VoxelDamageState state) {
        CLIENT_STATES.put(playerId, state);
    }

    public static void removeClientState(UUID playerId) {
        CLIENT_STATES.remove(playerId);
    }

    public static void clearClientStates() {
        CLIENT_STATES.clear();
    }

    public static VoxelDamageState stateFor(Player player) {
        return player.level().isClientSide()
                ? clientState(player.getUUID())
                : serverState(player.getUUID());
    }

    public static void resetServerState(UUID playerId) {
        SERVER_STATES.put(playerId, new VoxelDamageState());
    }

    public static void setServerState(UUID playerId, VoxelDamageState state) {
        SERVER_STATES.put(playerId, state);
    }

    public static void copyServerState(UUID sourceId, UUID targetId) {
        SERVER_STATES.put(targetId, VoxelDamageState.load(serverState(sourceId).save()));
    }

    public static void removeServerState(UUID playerId) {
        SERVER_STATES.remove(playerId);
        RECENT_IMPACTS.keySet().removeIf(key -> key.playerId.equals(playerId));
        PENDING_HITS.keySet().removeIf(key -> key.playerId.equals(playerId));
        LATEST_PENDING_HITS.remove(playerId);
    }

    public static boolean markImpactProcessed(UUID playerId, UUID sourceId, long gameTime) {
        pruneOldImpacts(gameTime);
        ImpactKey key = new ImpactKey(sourceId, playerId);
        Long previous = RECENT_IMPACTS.putIfAbsent(key, gameTime);
        return previous == null || previous.longValue() != gameTime;
    }

    public static void storePendingHit(UUID playerId, UUID sourceId, VoxelHitResolver.ResolvedHit hit, long gameTime) {
        storePendingHit(playerId, sourceId, hit, gameTime, false);
    }

    public static void storePendingHit(UUID playerId, UUID sourceId, VoxelHitResolver.ResolvedHit hit, long gameTime, boolean explosiveProjectile) {
        pruneOldImpacts(gameTime);
        StoredHit storedHit = new StoredHit(hit, gameTime, explosiveProjectile);
        PENDING_HITS.put(new ImpactKey(sourceId, playerId), storedHit);
        LATEST_PENDING_HITS.put(playerId, storedHit);
    }

    public static VoxelHitResolver.ResolvedHit consumePendingHit(UUID playerId, UUID sourceId) {
        StoredHit storedHit = PENDING_HITS.remove(new ImpactKey(sourceId, playerId));
        return storedHit != null ? storedHit.hit : null;
    }

    public static VoxelHitResolver.ResolvedHit consumeLatestPendingHit(UUID playerId, long gameTime) {
        pruneOldImpacts(gameTime);
        StoredHit storedHit = LATEST_PENDING_HITS.remove(playerId);
        return storedHit != null ? storedHit.hit : null;
    }

    public static boolean latestPendingHitWasExplosiveProjectile(UUID playerId, long gameTime) {
        pruneOldImpacts(gameTime);
        StoredHit storedHit = LATEST_PENDING_HITS.get(playerId);
        return storedHit != null && storedHit.explosiveProjectile;
    }

    public static void sync(ServerPlayer player) {
        syncTrackingAndSelf(player, player.getUUID());
    }

    public static void syncTo(ServerPlayer receiver, UUID playerId) {
        EntityDamageNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> receiver),
                new SyncPlayerDamagePacket(playerId, serverState(playerId).save())
        );
    }

    public static void syncTracking(Entity trackedEntity, UUID stateId) {
        EntityDamageNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY.with(() -> trackedEntity),
                new SyncPlayerDamagePacket(stateId, serverState(stateId).save())
        );
    }

    public static void syncTrackingAndSelf(ServerPlayer trackedEntity, UUID stateId) {
        EntityDamageNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> trackedEntity),
                new SyncPlayerDamagePacket(stateId, serverState(stateId).save())
        );
    }

    private static void pruneOldImpacts(long currentTick) {
        Iterator<Map.Entry<ImpactKey, Long>> iterator = RECENT_IMPACTS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<ImpactKey, Long> entry = iterator.next();
            if (currentTick - entry.getValue() > 2L) {
                iterator.remove();
            }
        }
        Iterator<Map.Entry<ImpactKey, StoredHit>> pendingIterator = PENDING_HITS.entrySet().iterator();
        while (pendingIterator.hasNext()) {
            Map.Entry<ImpactKey, StoredHit> entry = pendingIterator.next();
            if (currentTick - entry.getValue().gameTime > 2L) {
                pendingIterator.remove();
            }
        }
        Iterator<Map.Entry<UUID, StoredHit>> latestIterator = LATEST_PENDING_HITS.entrySet().iterator();
        while (latestIterator.hasNext()) {
            Map.Entry<UUID, StoredHit> entry = latestIterator.next();
            if (currentTick - entry.getValue().gameTime > 2L) {
                latestIterator.remove();
            }
        }
    }

    private record ImpactKey(UUID sourceId, UUID playerId) {
    }

    private record StoredHit(VoxelHitResolver.ResolvedHit hit, long gameTime, boolean explosiveProjectile) {
    }
}
