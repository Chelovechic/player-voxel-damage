package com.entitydamage.entitydamage;

import com.entitydamage.entitydamage.client.EntityDamageClientConfig;
import com.entitydamage.entitydamage.common.ModEntities;
import com.entitydamage.entitydamage.common.ModParticles;
import com.entitydamage.entitydamage.network.EntityDamageNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

@Mod(EntityDamageMod.MODID)
public final class EntityDamageMod {
    public static final String MODID = "entity_damage";
    public static final Logger LOGGER = LogUtils.getLogger();

    public EntityDamageMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, EntityDamageClientConfig.SPEC);
        ModEntities.ENTITY_TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
        ModParticles.PARTICLE_TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
        EntityDamageNetwork.register();
    }
}
