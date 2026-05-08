package com.entitydamage.entitydamage.mixin.tacz;

import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelDamageManager;
import com.entitydamage.entitydamage.common.VoxelHitResolver;
import com.entitydamage.entitydamage.common.RagdollHitResolver;
import com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity;
import com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity;
import com.tacz.guns.entity.EntityKineticBullet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Pseudo
@Mixin(targets = "com.tacz.guns.util.EntityUtil", remap = false)
public abstract class EntityUtilMixin {
    @Inject(method = "getHitResult", at = @At("HEAD"), cancellable = true, remap = false)
    private static void entityDamage$useVoxelPlayerHitboxes(
            Projectile bulletEntity,
            Entity entity,
            Vec3 startVec,
            Vec3 endVec,
            CallbackInfoReturnable<EntityKineticBullet.EntityResult> cir
    ) {
        if (!(entity instanceof Player player) || !player.isAlive()) {
            if (!(entity instanceof PlayerRagdollEntity ragdollEntity)) {
                if (!(entity instanceof DetachedBodyPartEntity detachedBodyPartEntity)) {
                    return;
                }
                VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(detachedBodyPartEntity, bulletEntity, startVec, endVec);
                if (hit == null) {
                    cir.setReturnValue(null);
                    return;
                }
                entityDamage$storePendingHit(detachedBodyPartEntity.getUUID(), bulletEntity, hit, detachedBodyPartEntity.level().getGameTime());
                cir.setReturnValue(new EntityKineticBullet.EntityResult(detachedBodyPartEntity, hit.worldHitPos(), hit.part() == VoxelBodyPart.HEAD));
                return;
            }
            VoxelHitResolver.ResolvedHit hit = RagdollHitResolver.resolve(ragdollEntity, bulletEntity, startVec, endVec);
            if (hit == null) {
                cir.setReturnValue(null);
                return;
            }
            entityDamage$storePendingHit(ragdollEntity.getUUID(), bulletEntity, hit, ragdollEntity.level().getGameTime());
            cir.setReturnValue(new EntityKineticBullet.EntityResult(ragdollEntity, hit.worldHitPos(), hit.part() == VoxelBodyPart.HEAD));
            return;
        }

        VoxelHitResolver.ResolvedHit hit = VoxelHitResolver.resolve(player, bulletEntity, startVec, endVec);
        if (hit == null) {
            cir.setReturnValue(null);
            return;
        }

        entityDamage$storePendingHit(player, bulletEntity, hit);
        cir.setReturnValue(new EntityKineticBullet.EntityResult(player, hit.worldHitPos(), hit.part() == VoxelBodyPart.HEAD));
    }

    @Inject(method = "findEntityOnPath", at = @At("RETURN"), cancellable = true, remap = false)
    private static void entityDamage$includePlayersOutsideVanillaBox(
            Projectile bulletEntity,
            Vec3 startVec,
            Vec3 endVec,
            CallbackInfoReturnable<EntityKineticBullet.EntityResult> cir
    ) {
        EntityKineticBullet.EntityResult best = cir.getReturnValue();
        double bestDistance = best != null ? best.getHitPos().distanceToSqr(startVec) : Double.MAX_VALUE;
        Entity owner = bulletEntity.getOwner();

        for (Player player : bulletEntity.level().players()) {
            if (!entityDamage$canHitSingleTarget(owner, player)) {
                continue;
            }

            EntityKineticBullet.EntityResult result = entityDamage$tracePlayer(player, bulletEntity, startVec, endVec);
            if (result == null) {
                continue;
            }

            double hitDistance = result.getHitPos().distanceToSqr(startVec);
            if (best == null || hitDistance < bestDistance) {
                best = result;
                bestDistance = hitDistance;
            }
        }

        cir.setReturnValue(best);
    }

    @Inject(method = "findEntitiesOnPath", at = @At("RETURN"), cancellable = true, remap = false)
    private static void entityDamage$replaceVanillaPlayerCandidates(
            Projectile bulletEntity,
            Vec3 startVec,
            Vec3 endVec,
            CallbackInfoReturnable<List<EntityKineticBullet.EntityResult>> cir
    ) {
        List<EntityKineticBullet.EntityResult> merged = new ArrayList<>();
        for (EntityKineticBullet.EntityResult result : cir.getReturnValue()) {
            if (!(result.getEntity() instanceof Player)) {
                merged.add(result);
            }
        }

        Entity owner = bulletEntity.getOwner();
        for (Player player : bulletEntity.level().players()) {
            if (!entityDamage$canHitPierceTarget(owner, player)) {
                continue;
            }

            EntityKineticBullet.EntityResult result = entityDamage$tracePlayer(player, bulletEntity, startVec, endVec);
            if (result != null) {
                merged.add(result);
            }
        }

        cir.setReturnValue(merged);
    }

    @Unique
    private static EntityKineticBullet.EntityResult entityDamage$tracePlayer(Player player, Projectile bulletEntity, Vec3 startVec, Vec3 endVec) {
        if (!entityDamage$isProjectileTarget(player)) {
            return null;
        }

        VoxelHitResolver.ResolvedHit hit = VoxelHitResolver.resolve(player, bulletEntity, startVec, endVec);
        if (hit == null) {
            return null;
        }

        entityDamage$storePendingHit(player, bulletEntity, hit);
        return new EntityKineticBullet.EntityResult(player, hit.worldHitPos(), hit.part() == VoxelBodyPart.HEAD);
    }

    @Unique
    private static void entityDamage$storePendingHit(Player player, Projectile bulletEntity, VoxelHitResolver.ResolvedHit hit) {
        if (bulletEntity.level().isClientSide()) {
            return;
        }
        entityDamage$storePendingHit(player.getUUID(), bulletEntity, hit, player.level().getGameTime());
    }

    @Unique
    private static void entityDamage$storePendingHit(UUID targetId, Projectile bulletEntity, VoxelHitResolver.ResolvedHit hit, long gameTime) {
        if (bulletEntity.level().isClientSide()) {
            return;
        }
        VoxelDamageManager.storePendingHit(targetId, bulletEntity.getUUID(), hit, gameTime, com.entitydamage.entitydamage.common.DamageImpactProfiles.isDirectExplosiveProjectile(bulletEntity));
    }

    @Unique
    private static boolean entityDamage$canHitSingleTarget(Entity owner, Player player) {
        if (!entityDamage$isProjectileTarget(player)) {
            return false;
        }
        if (owner != null && player.equals(owner)) {
            return false;
        }
        return owner == null || !player.isPassengerOfSameVehicle(owner);
    }

    @Unique
    private static boolean entityDamage$canHitPierceTarget(Entity owner, Player player) {
        if (!entityDamage$isProjectileTarget(player)) {
            return false;
        }
        if (owner != null && player.equals(owner)) {
            return false;
        }
        return owner == null || !player.equals(owner.getVehicle());
    }

    @Unique
    private static boolean entityDamage$isProjectileTarget(Player player) {
        return player.isAlive() && player.isPickable() && !player.isSpectator();
    }
}
