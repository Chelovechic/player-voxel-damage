package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.common.entity.PlayerLimbHitboxEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

public final class TaczCompat {
    private static final String HITBOX_ENTITY_CLASS = "com.entitydamage.entitydamage.common.entity.TaczPlayerLimbHitboxEntity";
    private static final String BULLET_CLASS = "com.tacz.guns.entity.EntityKineticBullet";
    private static final String RESULT_CLASS = "com.tacz.guns.entity.EntityKineticBullet$EntityResult";
    private static final String HIT_RESULT_CLASS = "com.tacz.guns.util.TacHitResult";
    private static final String HITBOX_HELPER_CLASS = "com.tacz.guns.util.HitboxHelper";
    private static final String IGUN_CLASS = "com.tacz.guns.api.item.IGun";
    private static final String GUN_OPERATOR_CLASS = "com.tacz.guns.api.entity.IGunOperator";
    private static final Constructor<?> ENTITY_RESULT_CTOR;
    private static final Constructor<?> TAC_HIT_RESULT_CTOR;
    private static final Method ON_HIT_ENTITY_METHOD;
    private static final Constructor<? extends PlayerLimbHitboxEntity> HITBOX_ENTITY_CTOR;
    private static final Method MAIN_HAND_GUN_METHOD;
    private static final Method GUN_OPERATOR_FROM_LIVING_METHOD;
    private static final Method GET_AIM_PROGRESS_METHOD;
    private static final Method GET_FIXED_BOUNDING_BOX_METHOD;

    static {
        Constructor<?> entityResultCtor = null;
        Constructor<?> tacHitResultCtor = null;
        Method onHitEntityMethod = null;
        Constructor<? extends PlayerLimbHitboxEntity> hitboxEntityCtor = null;
        Method mainHandGunMethod = null;
        Method gunOperatorFromLivingMethod = null;
        Method getAimProgressMethod = null;
        Method getFixedBoundingBoxMethod = null;

        try {
            Class<?> resultClass = Class.forName(RESULT_CLASS);
            Class<?> tacHitResultClass = Class.forName(HIT_RESULT_CLASS);
            Class<?> bulletClass = Class.forName(BULLET_CLASS);
            entityResultCtor = resultClass.getConstructor(Entity.class, Vec3.class, boolean.class);
            tacHitResultCtor = tacHitResultClass.getConstructor(resultClass);
            onHitEntityMethod = bulletClass.getDeclaredMethod("onHitEntity", tacHitResultClass, Vec3.class, Vec3.class);
            onHitEntityMethod.setAccessible(true);

            Class<?> iGunClass = Class.forName(IGUN_CLASS);
            mainHandGunMethod = iGunClass.getDeclaredMethod("mainHandHoldGun", LivingEntity.class);

            Class<?> gunOperatorClass = Class.forName(GUN_OPERATOR_CLASS);
            gunOperatorFromLivingMethod = gunOperatorClass.getDeclaredMethod("fromLivingEntity", LivingEntity.class);
            getAimProgressMethod = gunOperatorClass.getDeclaredMethod("getSynAimingProgress");

            Class<?> hitboxHelperClass = Class.forName(HITBOX_HELPER_CLASS);
            getFixedBoundingBoxMethod = hitboxHelperClass.getDeclaredMethod("getFixedBoundingBox", Entity.class, Entity.class);

            Class<?> hitboxClass = Class.forName(HITBOX_ENTITY_CLASS);
            @SuppressWarnings("unchecked")
            Constructor<? extends PlayerLimbHitboxEntity> ctor = (Constructor<? extends PlayerLimbHitboxEntity>) hitboxClass.getConstructor(EntityType.class, Level.class);
            hitboxEntityCtor = ctor;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }

        ENTITY_RESULT_CTOR = entityResultCtor;
        TAC_HIT_RESULT_CTOR = tacHitResultCtor;
        ON_HIT_ENTITY_METHOD = onHitEntityMethod;
        HITBOX_ENTITY_CTOR = hitboxEntityCtor;
        MAIN_HAND_GUN_METHOD = mainHandGunMethod;
        GUN_OPERATOR_FROM_LIVING_METHOD = gunOperatorFromLivingMethod;
        GET_AIM_PROGRESS_METHOD = getAimProgressMethod;
        GET_FIXED_BOUNDING_BOX_METHOD = getFixedBoundingBoxMethod;
    }

    private TaczCompat() {
    }

    public static boolean isTaczBullet(Entity entity) {
        return entity != null && BULLET_CLASS.equals(entity.getClass().getName());
    }

    public static PlayerLimbHitboxEntity createPlayerLimbHitboxEntity(EntityType<? extends PlayerLimbHitboxEntity> type, Level level) {
        if (HITBOX_ENTITY_CTOR != null) {
            try {
                return HITBOX_ENTITY_CTOR.newInstance(type, level);
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return new PlayerLimbHitboxEntity(type, level);
    }

    public static boolean isMainHandGun(LivingEntity entity) {
        if (entity == null || MAIN_HAND_GUN_METHOD == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(MAIN_HAND_GUN_METHOD.invoke(null, entity));
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    public static float getSynAimingProgress(LivingEntity entity) {
        if (entity == null || GUN_OPERATOR_FROM_LIVING_METHOD == null || GET_AIM_PROGRESS_METHOD == null) {
            return 0.0F;
        }
        try {
            Object operator = GUN_OPERATOR_FROM_LIVING_METHOD.invoke(null, entity);
            Object aimProgress = GET_AIM_PROGRESS_METHOD.invoke(operator);
            return aimProgress instanceof Number number ? number.floatValue() : 0.0F;
        } catch (ReflectiveOperationException | ClassCastException ignored) {
            return 0.0F;
        }
    }

    public static Vec3 getPlayerHitboxOffset(Entity entity, Entity owner) {
        if (entity == null || GET_FIXED_BOUNDING_BOX_METHOD == null) {
            return Vec3.ZERO;
        }
        try {
            Object result = GET_FIXED_BOUNDING_BOX_METHOD.invoke(null, entity, owner);
            if (result instanceof net.minecraft.world.phys.AABB fixedBoundingBox) {
                Vec3 currentCenter = entity.getBoundingBox().getCenter();
                Vec3 fixedCenter = fixedBoundingBox.getCenter();
                return fixedCenter.subtract(currentCenter);
            }
        } catch (ReflectiveOperationException ignored) {
        }
        return Vec3.ZERO;
    }

    public static boolean rerouteProjectileHit(Entity bullet, Entity target, Vec3 hitPos, boolean headshot) {
        if (!isTaczBullet(bullet) || ENTITY_RESULT_CTOR == null || TAC_HIT_RESULT_CTOR == null || ON_HIT_ENTITY_METHOD == null) {
            return false;
        }

        try {
            Vec3 start = bullet.position();
            Vec3 end = start.add(bullet.getDeltaMovement());
            Object entityResult = ENTITY_RESULT_CTOR.newInstance(target, hitPos, headshot);
            Object tacHitResult = TAC_HIT_RESULT_CTOR.newInstance(entityResult);
            ON_HIT_ENTITY_METHOD.invoke(bullet, tacHitResult, start, end);
            return true;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }
}
