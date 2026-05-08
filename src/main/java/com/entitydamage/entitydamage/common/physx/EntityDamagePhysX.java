package com.entitydamage.entitydamage.common.physx;

import de.fabmax.physxjni.Loader;
import physx.PxTopLevelFunctions;
import physx.common.PxDefaultAllocator;
import physx.common.PxDefaultCpuDispatcher;
import physx.common.PxDefaultErrorCallback;
import physx.common.PxFoundation;
import physx.common.PxTolerancesScale;
import physx.physics.PxMaterial;
import physx.physics.PxPhysics;

import java.util.concurrent.atomic.AtomicBoolean;

public final class EntityDamagePhysX {
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static PxDefaultAllocator allocator;
    private static PxDefaultErrorCallback errorCallback;
    private static PxFoundation foundation;
    private static PxTolerancesScale tolerances;
    private static PxPhysics physics;
    private static PxMaterial material;
    private static int version;

    private EntityDamagePhysX() {
    }

    public static void initialize() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        Loader.load();
        version = PxTopLevelFunctions.getPHYSICS_VERSION();
        allocator = new PxDefaultAllocator();
        errorCallback = new PxDefaultErrorCallback();
        foundation = PxTopLevelFunctions.CreateFoundation(version, allocator, errorCallback);
        tolerances = new PxTolerancesScale();
        physics = PxTopLevelFunctions.CreatePhysics(version, foundation, tolerances);
        material = physics.createMaterial(0.9F, 0.9F, 0.02F);
    }

    public static PxPhysics physics() {
        initialize();
        return physics;
    }

    public static PxTolerancesScale tolerances() {
        initialize();
        return tolerances;
    }

    public static PxMaterial material() {
        initialize();
        return material;
    }

    public static PxDefaultCpuDispatcher createDispatcher(int threads) {
        initialize();
        return PxTopLevelFunctions.DefaultCpuDispatcherCreate(Math.max(1, threads));
    }
}
