package com.entitydamage.entitydamage.client;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.common.VoxelDamageState;
import com.entitydamage.entitydamage.client.render.VoxelPlayerRenderer;
import com.entitydamage.entitydamage.common.VoxelDamageManager;
import com.entitydamage.entitydamage.common.VoxelPoseSyncManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EntityDamageMod.MODID, value = Dist.CLIENT)
public final class ClientRenderEvents {
    private ClientRenderEvents() {
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (player.isSpectator()) {
            return;
        }
        if (player.deathTime > 0 || player.isDeadOrDying() || player.getHealth() <= 0.0F) {
            event.setCanceled(true);
            return;
        }
        if (minecraft.player != null && player.isInvisibleTo(minecraft.player) && !minecraft.shouldEntityAppearGlowing(player)) {
            return;
        }
        boolean debugHitboxes = minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes();
        double distanceToLocal = 0.0D;
        if (minecraft.player != null) {
            distanceToLocal = minecraft.player.distanceToSqr(player);
            if (player == minecraft.player || debugHitboxes || distanceToLocal <= 81.0D) {
                VoxelPoseSyncManager.setClientPose(
                        player.getUUID(),
                        VoxelPlayerRenderer.captureRenderedPose(player, event.getRenderer(), event.getPartialTick()),
                        player.level().getGameTime()
                );
            } else {
                VoxelPoseSyncManager.removeClientPose(player.getUUID());
            }
        }
        VoxelDamageState state = VoxelDamageManager.clientState(player.getUUID());
        if (!debugHitboxes && !state.hasDamage()) {
            return;
        }
        if (!debugHitboxes && minecraft.player != null && player != minecraft.player && distanceToLocal > 18.0D * 18.0D) {
            return;
        }

        event.setCanceled(true);
        VoxelPlayerRenderer.render(player, event.getRenderer(), event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), state);
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        VoxelDamageManager.clearClientStates();
        VoxelPoseSyncManager.clearClientPoses();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        AbstractClientPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        if (!(minecraft.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        VoxelPoseSyncManager.setClientPose(
                player.getUUID(),
                VoxelPlayerRenderer.captureRenderedPose(player, renderer, minecraft.getFrameTime()),
                minecraft.level.getGameTime()
        );
    }

}
