package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = EntityDamageMod.MODID)
public final class RagdollServerEvents {
    private static final boolean RAGDOLL_SELF_TEST_ENABLED = Boolean.getBoolean("entity_damage.ragdoll_self_test_kill");
    private static final long SELF_TEST_DELAY_TICKS = 40L;
    private static final int LIMB_PARTS_MASK = (1 << VoxelBodyPart.HEAD.ordinal())
            | (1 << VoxelBodyPart.RIGHT_ARM.ordinal())
            | (1 << VoxelBodyPart.LEFT_ARM.ordinal())
            | (1 << VoxelBodyPart.RIGHT_LEG.ordinal())
            | (1 << VoxelBodyPart.LEFT_LEG.ordinal());
    private static final int FULL_PARTS_MASK = LIMB_PARTS_MASK | (1 << VoxelBodyPart.BODY.ordinal());
    private static final Map<UUID, Long> PENDING_SELF_TEST_KILLS = new HashMap<>();

    private RagdollServerEvents() {
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide() || player.isSpectator()) {
            return;
        }
        PlayerRagdollEntity ragdoll = ModEntities.PLAYER_RAGDOLL.get().create(player.serverLevel());
        if (ragdoll == null) {
            return;
        }
        ragdoll.bind(player);
        player.serverLevel().addFreshEntity(ragdoll);
        ServerRagdollManager.syncNow(ragdoll);

        long gameTime = player.serverLevel().getGameTime();
        DamageEventTracker.RecentDamage recentDamage = DamageEventTracker.lastDamage(player.getUUID());
        boolean craterChanged = applyPostDeathExplosionCrater(ragdoll, recentDamage);
        boolean goreChanged = applyExplosionGore(ragdoll, recentDamage);
        if (craterChanged || goreChanged) {
            VoxelDamageManager.syncTracking(ragdoll, ragdoll.getUUID());
        }
        if (recentDamage != null && recentDamage.explosive() && recentDamage.sourcePos() != null) {
            ServerRagdollManager.applyExplosionImpulse(
                    ragdoll,
                    recentDamage.sourcePos(),
                    recentDamage.isDirectExplosiveProjectile()
                            ? Math.max(6.0F, recentDamage.amount() * 0.45F)
                            : Math.max(3.5F, recentDamage.amount() * 0.24F)
            );
        }
        int detachMask = burstDetachMask(player.getUUID(), gameTime);
        double detachSpeed = detachMask != 0 ? 0.32D : 0.0D;
        if (recentDamage != null && recentDamage.explosive() && recentDamage.sourcePos() != null) {
            int explosionMask = explosionDetachMask(player, recentDamage, gameTime);
            if (explosionMask != 0) {
                detachMask |= explosionMask;
                detachSpeed = Math.max(detachSpeed, recentDamage.amount() >= 20.0F && recentDamage.healthBefore() > 10.0F ? 0.64D : 0.43D);
            }
        }
        if (detachMask != 0) {
            Vec3 origin = recentDamage != null && recentDamage.sourcePos() != null ? recentDamage.sourcePos() : player.position();
            if (recentDamage != null && recentDamage.explosive()) {
                ServerRagdollManager.detachNow(ragdoll, detachMask, origin, detachSpeed, 60);
            } else {
                ServerRagdollManager.scheduleDetach(ragdoll, detachMask, origin, detachSpeed);
            }
        }
        DamageEventTracker.clear(player.getUUID());
    }

    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        var explosion = event.getExplosion();
        Vec3 center = explosion.getPosition();
        double radius = estimateExplosionRadius(event);
        ServerRagdollManager.applyExplosionImpulse(serverLevel, center, Math.max(2.2F, (float) (radius * 2.6D)), Math.max(4.5D, radius * 3.0D));
        ServerDetachedPartManager.applyExplosionImpulse(serverLevel, center, Math.max(1.2F, (float) (radius * 1.1D)), Math.max(4.0D, radius * 2.5D));
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!RAGDOLL_SELF_TEST_ENABLED || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long dueTick = player.serverLevel().getGameTime() + SELF_TEST_DELAY_TICKS;
        PENDING_SELF_TEST_KILLS.put(player.getUUID(), dueTick);
        EntityDamageMod.LOGGER.info("Scheduled ragdoll self-test kill for {} at tick {}", player.getScoreboardName(), dueTick);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PENDING_SELF_TEST_KILLS.remove(player.getUUID());
            DamageEventTracker.clear(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer original) {
            DamageEventTracker.clear(original.getUUID());
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            DamageEventTracker.clear(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (RAGDOLL_SELF_TEST_ENABLED && !PENDING_SELF_TEST_KILLS.isEmpty()) {
            long gameTime = serverLevel.getGameTime();
            Iterator<Map.Entry<UUID, Long>> iterator = PENDING_SELF_TEST_KILLS.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, Long> entry = iterator.next();
                ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player == null || !player.isAlive()) {
                    iterator.remove();
                    continue;
                }
                if (gameTime < entry.getValue()) {
                    continue;
                }
                EntityDamageMod.LOGGER.info("Running ragdoll self-test kill for {}", player.getScoreboardName());
                player.kill();
                iterator.remove();
            }
        }
        ServerRagdollManager.tick(serverLevel);
        ServerDetachedPartManager.tick(serverLevel);
    }

    private static int burstDetachMask(UUID playerId, long gameTime) {
        int mask = 0;
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (DamageEventTracker.recentPartHits(playerId, part, gameTime) > 5) {
                if (part == VoxelBodyPart.BODY) {
                    return FULL_PARTS_MASK;
                }
                mask |= 1 << part.ordinal();
            }
        }
        return mask;
    }

    private static int explosionDetachMask(ServerPlayer player, DamageEventTracker.RecentDamage recentDamage, long gameTime) {
        if (recentDamage.amount() >= 20.0F && recentDamage.healthBefore() > 10.0F) {
            return FULL_PARTS_MASK;
        }
        if (recentDamage.isDirectExplosiveProjectile()) {
            return FULL_PARTS_MASK;
        }
        List<VoxelBodyPart> nearest = DamageEventTracker.partsByClosestRecentImpact(player.getUUID(), recentDamage.sourcePos(), gameTime);
        int count = 1 + player.getRandom().nextInt(3);
        int mask = 0;
        int used = 0;
        for (VoxelBodyPart part : nearest) {
            if (part == VoxelBodyPart.BODY) {
                continue;
            }
            mask |= 1 << part.ordinal();
            used++;
            if (used >= count) {
                break;
            }
        }
        if (mask != 0) {
            return mask;
        }
        for (VoxelBodyPart fallback : List.of(VoxelBodyPart.HEAD, VoxelBodyPart.RIGHT_ARM, VoxelBodyPart.LEFT_ARM, VoxelBodyPart.RIGHT_LEG, VoxelBodyPart.LEFT_LEG)) {
            mask |= 1 << fallback.ordinal();
            if (++used >= count) {
                break;
            }
        }
        return mask;
    }

    private static double estimateExplosionRadius(ExplosionEvent.Detonate event) {
        Vec3 center = event.getExplosion().getPosition();
        double radius = 0.0D;
        for (var pos : event.getAffectedBlocks()) {
            radius = Math.max(radius, Vec3.atCenterOf(pos).distanceTo(center));
        }
        for (var entity : event.getAffectedEntities()) {
            radius = Math.max(radius, entity.position().distanceTo(center));
        }
        return Math.max(2.5D, radius);
    }

    private static boolean applyPostDeathExplosionCrater(PlayerRagdollEntity ragdoll, DamageEventTracker.RecentDamage recentDamage) {
        if (recentDamage == null || !recentDamage.explosive() || recentDamage.sourcePos() == null) {
            return false;
        }
        VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(ragdoll, recentDamage.sourcePos());
        if (hit == null) {
            return false;
        }
        float craterDamage = Math.max(recentDamage.amount(), recentDamage.isDirectExplosiveProjectile() ? 28.0F : 14.0F);
        VoxelDamageState state = VoxelDamageManager.serverState(ragdoll.getUUID());
        if (recentDamage.isDirectExplosiveProjectile()) {
            return DamageImpactProfiles.applyDirectExplosiveImpact(state, hit, craterDamage);
        }
        return state.applyImpact(
                hit.part(),
                hit.voxelX(),
                hit.voxelY(),
                hit.voxelZ(),
                hit.stepX(),
                hit.stepY(),
                hit.stepZ(),
                hit.material(),
                VoxelDamageState.ImpactProfile.explosive(craterDamage, 2.4D + craterDamage * 0.18D, 4.4D + craterDamage * 0.08D, false, false)
        );
    }

    private static boolean applyExplosionGore(PlayerRagdollEntity ragdoll, DamageEventTracker.RecentDamage recentDamage) {
        if (recentDamage == null || !recentDamage.explosive() || recentDamage.sourcePos() == null || !(ragdoll.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        VoxelDamageState state = VoxelDamageManager.serverState(ragdoll.getUUID());
        boolean changed = false;
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (!ragdoll.isPartVisible(part)) {
                continue;
            }
            Vec3 center = RagdollHitResolver.worldBounds(ragdoll, part).getCenter();
            Vec3 spray = center.subtract(recentDamage.sourcePos());
            if (spray.lengthSqr() < 1.0E-6D) {
                spray = new Vec3(
                        serverLevel.random.nextDouble() - 0.5D,
                        serverLevel.random.nextDouble() * 0.8D + 0.2D,
                        serverLevel.random.nextDouble() - 0.5D
                );
            }
            BloodEffects.spawnExplosionBlood(serverLevel, center, spray, Math.max(10.0F, recentDamage.amount() * 0.65F));
            int extraImpacts = recentDamage.isDirectExplosiveProjectile() ? 1 + serverLevel.random.nextInt(2) : 1 + serverLevel.random.nextInt(2);
            for (int i = 0; i < extraImpacts; i++) {
                double voxelX = 0.15D + serverLevel.random.nextDouble() * Math.max(0.1D, part.sizeX() - 0.3D);
                double voxelY = 0.15D + serverLevel.random.nextDouble() * Math.max(0.1D, part.sizeY() - 0.3D);
                double voxelZ = 0.15D + serverLevel.random.nextDouble() * Math.max(0.1D, part.sizeZ() - 0.3D);
                int ix = net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.floor(voxelX), 0, part.sizeX() - 1);
                int iy = net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.floor(voxelY), 0, part.sizeY() - 1);
                int iz = net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.floor(voxelZ), 0, part.sizeZ() - 1);
                VoxelHitResolver.HitMaterial material = state.materialAt(part, part.index(ix, iy, iz));
                Vec3 direction = spray.normalize();
                if (recentDamage.isDirectExplosiveProjectile()) {
                    changed |= DamageImpactProfiles.applyDirectExplosiveImpact(
                            state,
                            part,
                            voxelX,
                            voxelY,
                            voxelZ,
                            direction.x,
                            direction.y,
                            direction.z,
                            material,
                            Math.max(10.0F, recentDamage.amount() * 0.52F)
                    );
                } else {
                    changed |= state.applyImpact(
                            part,
                            voxelX,
                            voxelY,
                            voxelZ,
                            direction.x,
                            direction.y,
                            direction.z,
                            material,
                            VoxelDamageState.ImpactProfile.explosive(
                                    Math.max(8.0F, recentDamage.amount() * 0.45F),
                                    4.0D + recentDamage.amount() * 0.16D,
                                    3.8D + recentDamage.amount() * 0.09D,
                                    serverLevel.random.nextBoolean(),
                                    false
                            )
                    );
                }
            }
        }
        return changed;
    }
}
