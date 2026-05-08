package com.entitydamage.entitydamage.common.physx;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import physx.PxTopLevelFunctions;
import physx.common.PxDefaultCpuDispatcher;
import physx.common.PxQuat;
import physx.common.PxTransform;
import physx.common.PxVec3;
import physx.physics.PxPairFilteringModeEnum;
import physx.physics.PxPhysics;
import physx.physics.PxFilterData;
import physx.physics.PxRigidActor;
import physx.physics.PxRigidStatic;
import physx.physics.PxScene;
import physx.physics.PxSceneDesc;
import physx.physics.PxSceneFlagEnum;
import physx.physics.PxSceneQueryUpdateModeEnum;
import physx.physics.PxShape;
import physx.physics.PxShapeFlagEnum;
import physx.physics.PxShapeFlags;
import physx.physics.PxSimulationFilterShader;
import physx.physics.PxSolverTypeEnum;
import physx.geometry.PxBoxGeometry;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class RagdollPhysicsWorld {
    private static final int STATIC_GROUP = 1;
    private static final int STATIC_MASK = 23;
    private static final float GRAVITY_Y = -9.81F;
    private static final int SUBSTEPS = 4;
    private static final float FIXED_STEP = 1.0F / (20.0F * SUBSTEPS);
    private static final double COLLIDER_MARGIN = 4.0D;
    private static final double ENTITY_COLLIDER_INFLATE_XZ = 0.08D;
    private static final double ENTITY_COLLIDER_INFLATE_Y = 0.05D;
    private static final double ENTITY_QUERY_INFLATE_XZ = 0.55D;
    private static final double ENTITY_QUERY_INFLATE_Y = 0.28D;
    private static final double MIN_BOX_SIZE = 1.0E-4D;
    private final Map<BlockShapeKey, StaticCollider> staticColliders = new HashMap<>();
    private final Map<Integer, EntityCollider> entityColliders = new HashMap<>();
    private final ServerLevel level;
    private final PxSceneDesc sceneDesc;
    private final PxDefaultCpuDispatcher dispatcher;
    private final PxScene scene;

    public RagdollPhysicsWorld(ServerLevel level) {
        this.level = level;
        PxPhysics physics = EntityDamagePhysX.physics();
        this.sceneDesc = new PxSceneDesc(EntityDamagePhysX.tolerances());
        PxVec3 gravity = new PxVec3(0.0F, GRAVITY_Y, 0.0F);
        this.sceneDesc.setGravity(gravity);
        gravity.destroy();

        this.dispatcher = EntityDamagePhysX.createDispatcher(Math.max(1, Runtime.getRuntime().availableProcessors() / 4));
        this.sceneDesc.setCpuDispatcher(this.dispatcher);
        PxSimulationFilterShader filterShader = PxTopLevelFunctions.DefaultFilterShader();
        this.sceneDesc.setFilterShader(filterShader);
        this.sceneDesc.setSolverType(PxSolverTypeEnum.ePGS);
        this.sceneDesc.setKineKineFilteringMode(PxPairFilteringModeEnum.eKILL);
        this.sceneDesc.setStaticKineFilteringMode(PxPairFilteringModeEnum.eKILL);
        this.sceneDesc.setSceneQueryUpdateMode(PxSceneQueryUpdateModeEnum.eBUILD_DISABLED_COMMIT_DISABLED);
        this.sceneDesc.getFlags().raise(PxSceneFlagEnum.eEXCLUDE_KINEMATICS_FROM_ACTIVE_ACTORS);
        this.sceneDesc.getFlags().raise(PxSceneFlagEnum.eENABLE_CCD);
        this.sceneDesc.getFlags().raise(PxSceneFlagEnum.eENABLE_PCM);
        this.sceneDesc.getFlags().raise(PxSceneFlagEnum.eENABLE_STABILIZATION);
        this.scene = physics.createScene(this.sceneDesc);
        this.scene.setCCDMaxPasses(4);
    }

    public ServerLevel level() {
        return level;
    }

    public void addActor(PxRigidActor actor) {
        this.scene.addActor(actor);
    }

    public void removeActor(PxRigidActor actor) {
        if (actor.getScene() != null) {
            this.scene.removeActor(actor, false);
        }
    }

    public void simulate(Collection<? extends PhysicsBoundsProvider> rigs) {
        updateStaticCollision(rigs);
        updateEntityCollision(rigs);
        for (int step = 0; step < SUBSTEPS; step++) {
            this.scene.simulate(FIXED_STEP);
            this.scene.fetchResults(true);
        }
    }

    public void destroy() {
        for (StaticCollider collider : staticColliders.values()) {
            destroyCollider(collider);
        }
        staticColliders.clear();
        for (EntityCollider collider : entityColliders.values()) {
            destroyCollider(collider.actor());
        }
        entityColliders.clear();
        this.scene.release();
        this.dispatcher.destroy();
        this.sceneDesc.destroy();
    }

    private void updateStaticCollision(Collection<? extends PhysicsBoundsProvider> rigs) {
        Set<BlockShapeKey> desired = new HashSet<>();
        for (PhysicsBoundsProvider rig : rigs) {
            AABB area = rig.physicsBounds().inflate(COLLIDER_MARGIN);
            int minX = (int) Math.floor(area.minX);
            int minY = (int) Math.floor(area.minY);
            int minZ = (int) Math.floor(area.minZ);
            int maxX = (int) Math.ceil(area.maxX);
            int maxY = (int) Math.ceil(area.maxY);
            int maxZ = (int) Math.ceil(area.maxZ);
            BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();

            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        blockPos.set(x, y, z);
                        if (!level.hasChunkAt(blockPos)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(blockPos);
                        if (state.isAir()) {
                            continue;
                        }
                        VoxelShape collisionShape = state.getCollisionShape(level, blockPos);
                        if (collisionShape.isEmpty()) {
                            continue;
                        }
                        for (AABB localBox : collisionShape.toAabbs()) {
                            if (localBox.getXsize() < MIN_BOX_SIZE || localBox.getYsize() < MIN_BOX_SIZE || localBox.getZsize() < MIN_BOX_SIZE) {
                                continue;
                            }
                            BlockShapeKey key = new BlockShapeKey(
                                    blockPos.immutable(),
                                    localBox.minX,
                                    localBox.minY,
                                    localBox.minZ,
                                    localBox.maxX,
                                    localBox.maxY,
                                    localBox.maxZ
                            );
                            desired.add(key);
                            if (!staticColliders.containsKey(key)) {
                                staticColliders.put(key, createCollider(key));
                            }
                        }
                    }
                }
            }
        }

        staticColliders.entrySet().removeIf(entry -> {
            if (desired.contains(entry.getKey())) {
                return false;
            }
            destroyCollider(entry.getValue());
            return true;
        });
    }

    private void updateEntityCollision(Collection<? extends PhysicsBoundsProvider> rigs) {
        for (EntityCollider collider : entityColliders.values()) {
            destroyCollider(collider.actor());
        }
        entityColliders.clear();

        Set<Integer> processed = new HashSet<>();
        for (PhysicsBoundsProvider rig : rigs) {
            AABB tightBounds = rig.physicsBounds().inflate(0.04D, 0.02D, 0.04D);
            AABB queryBounds = rig.physicsBounds().inflate(ENTITY_QUERY_INFLATE_XZ, ENTITY_QUERY_INFLATE_Y, ENTITY_QUERY_INFLATE_XZ);
            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, queryBounds, entity -> entity.isAlive() && !entity.isSpectator())) {
                AABB rawBox = living.getBoundingBox();
                if (!rawBox.inflate(0.04D, 0.02D, 0.04D).intersects(tightBounds)) {
                    continue;
                }
                if (!processed.add(living.getId())) {
                    continue;
                }
                AABB box = rawBox.inflate(ENTITY_COLLIDER_INFLATE_XZ, ENTITY_COLLIDER_INFLATE_Y, ENTITY_COLLIDER_INFLATE_XZ);
                if (box.getXsize() < MIN_BOX_SIZE || box.getYsize() < MIN_BOX_SIZE || box.getZsize() < MIN_BOX_SIZE) {
                    continue;
                }
                entityColliders.put(living.getId(), new EntityCollider(createActorForBox(box)));
            }
        }
    }

    private StaticCollider createCollider(BlockShapeKey key) {
        double sizeX = key.maxX - key.minX;
        double sizeY = key.maxY - key.minY;
        double sizeZ = key.maxZ - key.minZ;
        double centerX = key.pos.getX() + (key.minX + key.maxX) * 0.5D;
        double centerY = key.pos.getY() + (key.minY + key.maxY) * 0.5D;
        double centerZ = key.pos.getZ() + (key.minZ + key.maxZ) * 0.5D;

        PxVec3 position = new PxVec3((float) centerX, (float) centerY, (float) centerZ);
        PxQuat rotation = new PxQuat(0.0F, 0.0F, 0.0F, 1.0F);
        PxTransform transform = new PxTransform(position, rotation);
        PxShapeFlags flags = new PxShapeFlags((byte) (PxShapeFlagEnum.eSIMULATION_SHAPE.value | PxShapeFlagEnum.eSCENE_QUERY_SHAPE.value));
        PxBoxGeometry geometry = new PxBoxGeometry((float) (sizeX * 0.5D), (float) (sizeY * 0.5D), (float) (sizeZ * 0.5D));
        PxRigidStatic actor = EntityDamagePhysX.physics().createRigidStatic(transform);
        PxShape shape = EntityDamagePhysX.physics().createShape(geometry, EntityDamagePhysX.material(), true, flags);
        PxFilterData filterData = new PxFilterData(STATIC_GROUP, STATIC_MASK, 0, 0);
        shape.setSimulationFilterData(filterData);
        shape.setQueryFilterData(filterData);
        shape.setContactOffset(0.05F);
        shape.setRestOffset(0.0F);
        actor.attachShape(shape);
        shape.release();
        this.scene.addActor(actor);

        filterData.destroy();
        geometry.destroy();
        flags.destroy();
        transform.destroy();
        rotation.destroy();
        position.destroy();
        return new StaticCollider(actor);
    }

    private PxRigidStatic createActorForBox(AABB box) {
        double sizeX = box.getXsize();
        double sizeY = box.getYsize();
        double sizeZ = box.getZsize();
        double centerX = (box.minX + box.maxX) * 0.5D;
        double centerY = (box.minY + box.maxY) * 0.5D;
        double centerZ = (box.minZ + box.maxZ) * 0.5D;

        PxVec3 position = new PxVec3((float) centerX, (float) centerY, (float) centerZ);
        PxQuat rotation = new PxQuat(0.0F, 0.0F, 0.0F, 1.0F);
        PxTransform transform = new PxTransform(position, rotation);
        PxShapeFlags flags = new PxShapeFlags((byte) (PxShapeFlagEnum.eSIMULATION_SHAPE.value | PxShapeFlagEnum.eSCENE_QUERY_SHAPE.value));
        PxBoxGeometry geometry = new PxBoxGeometry((float) (sizeX * 0.5D), (float) (sizeY * 0.5D), (float) (sizeZ * 0.5D));
        PxRigidStatic actor = EntityDamagePhysX.physics().createRigidStatic(transform);
        PxShape shape = EntityDamagePhysX.physics().createShape(geometry, EntityDamagePhysX.material(), true, flags);
        PxFilterData filterData = new PxFilterData(STATIC_GROUP, STATIC_MASK, 0, 0);
        shape.setSimulationFilterData(filterData);
        shape.setQueryFilterData(filterData);
        shape.setContactOffset(0.04F);
        shape.setRestOffset(0.0F);
        actor.attachShape(shape);
        shape.release();
        this.scene.addActor(actor);

        filterData.destroy();
        geometry.destroy();
        flags.destroy();
        transform.destroy();
        rotation.destroy();
        position.destroy();
        return actor;
    }

    private void destroyCollider(StaticCollider collider) {
        destroyCollider(collider.actor);
    }

    private void destroyCollider(PxRigidStatic actor) {
        if (actor.getScene() != null) {
            this.scene.removeActor(actor, false);
        }
        actor.release();
    }

    private record BlockShapeKey(BlockPos pos, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
    }

    private record StaticCollider(PxRigidStatic actor) {
    }

    private record EntityCollider(PxRigidStatic actor) {
    }
}
