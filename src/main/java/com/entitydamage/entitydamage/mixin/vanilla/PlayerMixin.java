package com.entitydamage.entitydamage.mixin.vanilla;

import com.entitydamage.entitydamage.common.PreciseHitboxHelper;
import com.entitydamage.entitydamage.common.VoxelHitResolver;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "m_5706_", at = @At("HEAD"), remap = false)
    private void entityDamage$storePrecisePlayerMeleeHit(Entity target, CallbackInfo ci) {
        Player attacker = (Player) (Object) this;
        if (attacker.level().isClientSide() || !(target instanceof Player playerTarget)) {
            return;
        }

        VoxelHitResolver.ResolvedHit hit = PreciseHitboxHelper.resolveMeleeHit(playerTarget, attacker);
        if (hit != null) {
            PreciseHitboxHelper.storePendingHit(playerTarget, attacker, hit);
        }
    }
}
