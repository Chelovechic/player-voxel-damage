package com.entitydamage.entitydamage.client;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.client.particle.BloodDropParticle;
import com.entitydamage.entitydamage.client.render.BloodDecalRenderer;
import com.entitydamage.entitydamage.client.render.NoopEntityRenderer;
import com.entitydamage.entitydamage.client.render.VoxelDetachedLimbRenderer;
import com.entitydamage.entitydamage.client.render.VoxelRagdollRenderer;
import com.entitydamage.entitydamage.common.ModEntities;
import com.entitydamage.entitydamage.common.ModParticles;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EntityDamageMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientModEvents {
    private ClientModEvents() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.PLAYER_LIMB_HITBOX.get(), NoopEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_RAGDOLL.get(), VoxelRagdollRenderer::new);
        event.registerEntityRenderer(ModEntities.DETACHED_BODY_PART.get(), VoxelDetachedLimbRenderer::new);
        event.registerEntityRenderer(ModEntities.BLOOD_DECAL.get(), BloodDecalRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.BLOOD_DROP.get(), BloodDropParticle.Provider::new);
    }
}
