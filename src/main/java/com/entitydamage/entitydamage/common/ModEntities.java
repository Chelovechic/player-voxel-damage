package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.common.entity.BloodDecalEntity;
import com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity;
import com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity;
import com.entitydamage.entitydamage.common.entity.PlayerLimbHitboxEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, EntityDamageMod.MODID);
    public static final RegistryObject<EntityType<PlayerLimbHitboxEntity>> PLAYER_LIMB_HITBOX = ENTITY_TYPES.register(
            "player_limb_hitbox",
            () -> EntityType.Builder.<PlayerLimbHitboxEntity>of(TaczCompat::createPlayerLimbHitboxEntity, MobCategory.MISC)
                    .sized(0.05F, 0.05F)
                    .noSave()
                    .noSummon()
                    .clientTrackingRange(0)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(new ResourceLocation(EntityDamageMod.MODID, "player_limb_hitbox").toString())
    );
    public static final RegistryObject<EntityType<PlayerRagdollEntity>> PLAYER_RAGDOLL = ENTITY_TYPES.register(
            "player_ragdoll",
            () -> EntityType.Builder.<PlayerRagdollEntity>of(PlayerRagdollEntity::new, MobCategory.MISC)
                    .sized(0.8F, 1.8F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build(new ResourceLocation(EntityDamageMod.MODID, "player_ragdoll").toString())
    );
    public static final RegistryObject<EntityType<DetachedBodyPartEntity>> DETACHED_BODY_PART = ENTITY_TYPES.register(
            "detached_body_part",
            () -> EntityType.Builder.<DetachedBodyPartEntity>of(DetachedBodyPartEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(48)
                    .updateInterval(1)
                    .build(new ResourceLocation(EntityDamageMod.MODID, "detached_body_part").toString())
    );
    public static final RegistryObject<EntityType<BloodDecalEntity>> BLOOD_DECAL = ENTITY_TYPES.register(
            "blood_decal",
            () -> EntityType.Builder.<BloodDecalEntity>of(BloodDecalEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .noSave()
                    .noSummon()
                    .clientTrackingRange(32)
                    .updateInterval(2)
                    .build(new ResourceLocation(EntityDamageMod.MODID, "blood_decal").toString())
    );

    private ModEntities() {
    }
}
