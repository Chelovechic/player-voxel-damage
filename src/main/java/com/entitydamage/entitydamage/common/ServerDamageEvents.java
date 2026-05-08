package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = EntityDamageMod.MODID)
public final class ServerDamageEvents {
    private static final int BLEED_DURATION_TICKS = 120;
    private static final int FULL_HEALTH_REGEN_DELAY_TICKS = 400;
    private static final Map<UUID, BleedingState> ACTIVE_BLEEDS = new HashMap<>();
    private static final Map<UUID, Integer> FULL_HEALTH_TICKS = new HashMap<>();

    private ServerDamageEvents() {
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        Entity direct = event.getSource().getDirectEntity();
        if (event.getAmount() <= 0.0F) {
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        float healthBefore = player.getHealth();
        long gameTime = serverPlayer.serverLevel().getGameTime();
        boolean latestExplosiveProjectile = direct == null && VoxelDamageManager.latestPendingHitWasExplosiveProjectile(serverPlayer.getUUID(), gameTime);
        boolean directExplosiveProjectile = latestExplosiveProjectile || DamageImpactProfiles.isDirectExplosiveProjectile(event.getSource(), direct);
        if (direct != null && !VoxelDamageManager.markImpactProcessed(serverPlayer.getUUID(), direct.getUUID(), gameTime)) {
            return;
        }

        VoxelHitResolver.ResolvedHit hit = direct != null
                ? VoxelDamageManager.consumePendingHit(serverPlayer.getUUID(), direct.getUUID())
                : VoxelDamageManager.consumeLatestPendingHit(serverPlayer.getUUID(), gameTime);
        if (hit == null) {
            hit = resolveFallbackHit(serverPlayer, direct, event.getSource());
        }
        if (hit == null) {
            DamageEventTracker.recordDamage(serverPlayer, event.getSource(), event.getAmount(), healthBefore, null, directExplosiveProjectile);
            return;
        }

        VoxelDamageState state = VoxelDamageManager.serverState(serverPlayer.getUUID());
        boolean directExplosiveHit = directExplosiveProjectile && event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION);
        boolean changed = directExplosiveHit
                ? DamageImpactProfiles.applyDirectExplosiveImpact(state, hit, event.getAmount())
                : state.applyImpact(
                hit.part(),
                hit.voxelX(),
                hit.voxelY(),
                hit.voxelZ(),
                hit.stepX(),
                hit.stepY(),
                hit.stepZ(),
                hit.material(),
                DamageImpactProfiles.fromSource(event.getSource(), direct, event.getAmount(), false)
        );
        DamageEventTracker.recordDamage(serverPlayer, event.getSource(), event.getAmount(), healthBefore, hit, directExplosiveProjectile);
        if (directExplosiveHit) {
            BloodEffects.spawnExplosionBlood(serverPlayer.serverLevel(), hit.worldHitPos(), impactVelocity(player, event.getSource(), direct, hit.worldHitPos()), event.getAmount());
        } else {
            BloodEffects.spawnImpactBlood(serverPlayer.serverLevel(), hit.worldHitPos(), impactVelocity(player, event.getSource(), direct, hit.worldHitPos()), event.getAmount());
        }
        if (isBulletImpact(event.getSource(), direct)) {
            refreshBleeding(serverPlayer, hit.part(), event.getAmount());
        }
        FULL_HEALTH_TICKS.remove(serverPlayer.getUUID());

        if (changed) {
            VoxelDamageManager.sync(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        if (!player.isAlive() || player.isSpectator()) {
            ACTIVE_BLEEDS.remove(player.getUUID());
            FULL_HEALTH_TICKS.remove(player.getUUID());
            return;
        }
        tickBleeding(player);
        tickVoxelRecovery(player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer receiver)) {
            return;
        }
        for (ServerPlayer other : receiver.server.getPlayerList().getPlayers()) {
            VoxelDamageManager.syncTo(receiver, other.getUUID());
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer tracker)) {
            return;
        }
        if (event.getTarget() instanceof Player targetPlayer) {
            VoxelDamageManager.syncTo(tracker, targetPlayer.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player) {
            VoxelDamageManager.resetServerState(player.getUUID());
            VoxelPoseSyncManager.removeServerPose(player.getUUID());
            VoxelDamageManager.sync(player);
            ACTIVE_BLEEDS.remove(player.getUUID());
            FULL_HEALTH_TICKS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        VoxelDamageManager.removeServerState(event.getEntity().getUUID());
        VoxelPoseSyncManager.removeServerPose(event.getEntity().getUUID());
        ACTIVE_BLEEDS.remove(event.getEntity().getUUID());
        FULL_HEALTH_TICKS.remove(event.getEntity().getUUID());
    }

    private static VoxelHitResolver.ResolvedHit resolveFallbackHit(ServerPlayer target, Entity direct, net.minecraft.world.damagesource.DamageSource source) {
        if (TaczCompat.isTaczBullet(direct)) {
            return VoxelHitResolver.resolve(target, direct);
        }
        if (direct instanceof Projectile projectile) {
            Vec3 start = projectile.position();
            Vec3 end = start.add(projectile.getDeltaMovement());
            return VoxelHitResolver.resolve(target, start, end);
        }
        if (direct instanceof LivingEntity living) {
            return PreciseHitboxHelper.resolveMeleeHit(target, living);
        }
        Vec3 sourcePos = source.getSourcePosition();
        if (sourcePos != null) {
            return VoxelHitResolver.resolve(target, sourcePos);
        }
        return null;
    }

    private static Vec3 impactVelocity(Player target, net.minecraft.world.damagesource.DamageSource source, Entity direct, Vec3 hitPos) {
        if (direct == null) {
            Vec3 sourcePos = source.getSourcePosition();
            if (sourcePos != null) {
                Vec3 delta = hitPos.subtract(sourcePos);
                if (delta.lengthSqr() > 1.0E-6D) {
                    return delta.normalize().scale(0.55D);
                }
            }
            return target.getLookAngle().scale(-0.25D);
        }
        Vec3 movement = direct.getDeltaMovement();
        if (movement.lengthSqr() > 1.0E-6D) {
            return movement;
        }
        if (direct instanceof LivingEntity living) {
            return living.getLookAngle().scale(0.45D);
        }
        return new Vec3(0.0D, 0.0D, 0.45D);
    }

    private static void refreshBleeding(ServerPlayer player, VoxelBodyPart part, float amount) {
        BleedingState state = ACTIVE_BLEEDS.computeIfAbsent(player.getUUID(), ignored -> new BleedingState());
        state.remainingTicks = BLEED_DURATION_TICKS;
        state.part = part;
        float partBonus = switch (part) {
            case HEAD -> 1.35F;
            case BODY -> 0.8F;
            case RIGHT_ARM, LEFT_ARM -> 0.45F;
            case RIGHT_LEG, LEFT_LEG -> 0.3F;
        };
        float hitIntensity = Mth.clamp(1.8F + amount * 0.6F + partBonus, 2.2F, 10.5F);
        state.intensity = Mth.clamp(Math.max(state.intensity * 0.72F, hitIntensity), 2.2F, 10.5F);
    }

    private static void tickBleeding(ServerPlayer player) {
        BleedingState state = ACTIVE_BLEEDS.get(player.getUUID());
        if (state == null) {
            return;
        }
        state.remainingTicks--;
        if (state.remainingTicks <= 0) {
            ACTIVE_BLEEDS.remove(player.getUUID());
            return;
        }
        int interval = state.intensity >= 7.0F ? 3 : 4;
        if (state.remainingTicks % interval != 0 || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 anchor = bleedAnchor(player, state.part)
                .add((serverLevel.random.nextDouble() - 0.5D) * 0.10D, serverLevel.random.nextDouble() * 0.06D, (serverLevel.random.nextDouble() - 0.5D) * 0.10D);
        BloodEffects.spawnBleedingDrip(serverLevel, anchor, state.intensity);
    }

    private static void tickVoxelRecovery(ServerPlayer player) {
        UUID playerId = player.getUUID();
        if (player.getHealth() < player.getMaxHealth() - 0.001F) {
            FULL_HEALTH_TICKS.remove(playerId);
            return;
        }
        int fullHealthTicks = FULL_HEALTH_TICKS.getOrDefault(playerId, 0) + 1;
        FULL_HEALTH_TICKS.put(playerId, fullHealthTicks);
        if (fullHealthTicks < FULL_HEALTH_REGEN_DELAY_TICKS || player.tickCount % 4 != 0) {
            return;
        }
        VoxelDamageState state = VoxelDamageManager.serverState(playerId);
        if (state.hasDamage() && state.restoreGradually(2)) {
            VoxelDamageManager.sync(player);
        }
    }

    private static boolean isBulletImpact(net.minecraft.world.damagesource.DamageSource source, Entity direct) {
        return !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                && (TaczCompat.isTaczBullet(direct) || direct instanceof Projectile);
    }

    private static Vec3 bleedAnchor(ServerPlayer player, VoxelBodyPart part) {
        Vec3 localOffset = switch (part) {
            case HEAD -> new Vec3(0.0D, 1.48D, 0.0D);
            case BODY -> new Vec3(0.0D, 1.02D, 0.0D);
            case RIGHT_ARM -> new Vec3(-0.34D, 1.05D, 0.0D);
            case LEFT_ARM -> new Vec3(0.34D, 1.05D, 0.0D);
            case RIGHT_LEG -> new Vec3(-0.16D, 0.58D, 0.0D);
            case LEFT_LEG -> new Vec3(0.16D, 0.58D, 0.0D);
        };
        float yawRadians = -player.yBodyRot * Mth.DEG_TO_RAD;
        double sin = Math.sin(yawRadians);
        double cos = Math.cos(yawRadians);
        double x = localOffset.x * cos - localOffset.z * sin;
        double z = localOffset.x * sin + localOffset.z * cos;
        return player.position().add(x, localOffset.y, z);
    }

    private static final class BleedingState {
        private int remainingTicks;
        private VoxelBodyPart part = VoxelBodyPart.BODY;
        private float intensity = 1.0F;
    }
}
