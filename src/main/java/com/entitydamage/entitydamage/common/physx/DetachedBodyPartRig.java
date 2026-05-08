package com.entitydamage.entitydamage.common.physx;

import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelPoseSnapshot;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import physx.common.PxQuat;
import physx.common.PxTransform;
import physx.common.PxVec3;
import physx.extensions.PxRigidBodyExt;
import physx.geometry.PxBoxGeometry;
import physx.physics.PxFilterData;
import physx.physics.PxForceModeEnum;
import physx.physics.PxRigidActor;
import physx.physics.PxRigidBodyFlagEnum;
import physx.physics.PxRigidDynamic;
import physx.physics.PxShape;
import physx.physics.PxShapeFlagEnum;
import physx.physics.PxShapeFlags;

public final class DetachedBodyPartRig implements PhysicsBoundsProvider {
    private static final int DYNAMIC_GROUP = 2;
    private static final int DYNAMIC_MASK = 23;
    private static final float DENSITY = 0.42F;
    private static final float LINEAR_DAMPING = 0.22F;
    private static final float ANGULAR_DAMPING = 0.32F;
    private static final float CONTACT_REPORT_THRESHOLD = 0.18F;
    private static final double MODEL_SCALE = PlayerRagdollRig.MODEL_SCALE;
    private static final double PIXEL = MODEL_SCALE / 16.0D;

    private final RagdollPhysicsWorld world;
    private final VoxelBodyPart part;
    private final Vector3f centerOffsetFromOrigin;
    private final double width;
    private final double height;
    private final double depth;
    private final PxRigidDynamic actor;
    private Vec3 previousPosition = Vec3.ZERO;
    private Vec3 currentPosition = Vec3.ZERO;
    private Quaternionf previousRotation = new Quaternionf();
    private Quaternionf currentRotation = new Quaternionf();

    public DetachedBodyPartRig(RagdollPhysicsWorld world, VoxelBodyPart part, VoxelPoseSnapshot.PartData partData, Vec3 basePosition, Vec3 initialVelocity) {
        this.world = world;
        this.part = part;
        this.centerOffsetFromOrigin = centerOffset(part);
        this.width = part.sizeX() * PIXEL;
        this.height = part.sizeY() * PIXEL;
        this.depth = part.sizeZ() * PIXEL;

        VoxelPoseSnapshot.PartData.TransformData transformData = partData.transform();
        Vec3 pivot = basePosition.add(transformData.translation().x, transformData.translation().y, transformData.translation().z);
        Quaternionf rotation = new Quaternionf(transformData.rotation()).normalize();
        Vec3 center = pivot.add(rotate(rotation, centerOffsetFromOrigin));
        this.actor = createActor(center, rotation);
        applyLinearVelocity(initialVelocity != null ? initialVelocity.scale(20.0D) : Vec3.ZERO);
        captureCurrent(true);
    }

    public VoxelBodyPart part() {
        return part;
    }

    public void beginTick() {
        this.previousPosition = currentPosition;
        this.previousRotation = new Quaternionf(currentRotation);
    }

    public void captureCurrentState() {
        captureCurrent(false);
    }

    public AABB physicsBounds() {
        return AABB.ofSize(currentPosition, width, height, depth).inflate(0.14D, 0.10D, 0.14D);
    }

    public Vec3 entitySyncPosition() {
        return currentPosition;
    }

    public Vec3 entitySyncVelocity() {
        return currentPosition.subtract(previousPosition);
    }

    public void applyImpactImpulse(Vec3 hitPos, Vec3 velocity, float amount) {
        Vec3 direction = velocity.lengthSqr() > 1.0E-6D ? velocity.normalize() : new Vec3(0.0D, 0.3D, 0.0D);
        double speed = Math.min(velocity.length(), 2.4D);
        double strength = Mth.clamp(0.018D + speed * 0.016D + Math.min(amount, 12.0F) * 0.0016D, 0.016D, 0.06D);
        addImpulse(direction.scale(strength));
    }

    public void applyExplosionImpulse(Vec3 center, float strength) {
        Vec3 direction = currentPosition.subtract(center);
        if (direction.lengthSqr() < 1.0E-6D) {
            direction = new Vec3(0.0D, 1.0D, 0.0D);
        }
        double distance = Math.max(0.35D, direction.length());
        Vec3 radial = direction.normalize();
        Vec3 impulse = radial.scale(Math.min(0.26D, strength / (distance * distance * 1.2D)))
                .add(0.0D, Math.min(0.24D, 0.04D + strength * 0.04D), 0.0D);
        addImpulse(impulse);
    }

    public VoxelPoseSnapshot captureSnapshot(Vec3 basePosition) {
        VoxelPoseSnapshot.PartData[] parts = new VoxelPoseSnapshot.PartData[VoxelBodyPart.values().length];
        parts[part.ordinal()] = toSnapshot(basePosition);
        return new VoxelPoseSnapshot(0.0F, parts);
    }

    public void destroy() {
        world.removeActor(actor);
        actor.release();
    }

    private PxRigidDynamic createActor(Vec3 center, Quaternionf rotation) {
        PxVec3 pxCenter = new PxVec3((float) center.x, (float) center.y, (float) center.z);
        PxQuat pxRotation = new PxQuat(rotation.x, rotation.y, rotation.z, rotation.w);
        PxTransform transform = new PxTransform(pxCenter, pxRotation);
        PxShapeFlags shapeFlags = new PxShapeFlags((byte) (PxShapeFlagEnum.eSIMULATION_SHAPE.value | PxShapeFlagEnum.eSCENE_QUERY_SHAPE.value));
        PxBoxGeometry geometry = new PxBoxGeometry((float) (width * 0.5D), (float) (height * 0.5D), (float) (depth * 0.5D));
        PxShape shape = EntityDamagePhysX.physics().createShape(geometry, EntityDamagePhysX.material(), true, shapeFlags);
        PxFilterData filterData = new PxFilterData(DYNAMIC_GROUP, DYNAMIC_MASK, 0, 0);
        shape.setSimulationFilterData(filterData);
        shape.setQueryFilterData(filterData);
        shape.setContactOffset(0.10F);
        shape.setRestOffset(0.0F);

        PxRigidDynamic rigidDynamic = EntityDamagePhysX.physics().createRigidDynamic(transform);
        rigidDynamic.attachShape(shape);
        shape.release();
        PxRigidBodyExt.updateMassAndInertia(rigidDynamic, DENSITY);
        rigidDynamic.setRigidBodyFlag(PxRigidBodyFlagEnum.eENABLE_CCD, true);
        rigidDynamic.setMinCCDAdvanceCoefficient(0.15F);
        rigidDynamic.setMaxDepenetrationVelocity(2.2F);
        rigidDynamic.setSolverIterationCounts(12, 4);
        rigidDynamic.setLinearDamping(LINEAR_DAMPING);
        rigidDynamic.setAngularDamping(ANGULAR_DAMPING);
        rigidDynamic.setContactReportThreshold(CONTACT_REPORT_THRESHOLD);
        world.addActor(rigidDynamic);

        filterData.destroy();
        geometry.destroy();
        shapeFlags.destroy();
        transform.destroy();
        pxRotation.destroy();
        pxCenter.destroy();
        return rigidDynamic;
    }

    private void applyLinearVelocity(Vec3 velocity) {
        PxVec3 pxVelocity = new PxVec3((float) velocity.x, (float) velocity.y, (float) velocity.z);
        actor.setLinearVelocity(pxVelocity, true);
        pxVelocity.destroy();
    }

    private void addImpulse(Vec3 impulse) {
        PxVec3 pxImpulse = new PxVec3((float) impulse.x, (float) impulse.y, (float) impulse.z);
        actor.addForce(pxImpulse, PxForceModeEnum.eIMPULSE);
        pxImpulse.destroy();
    }

    private void captureCurrent(boolean setPrevious) {
        PxTransform transform = actor.getGlobalPose();
        PxVec3 position = transform.getP();
        PxQuat rotation = transform.getQ();
        this.currentPosition = new Vec3(position.getX(), position.getY(), position.getZ());
        this.currentRotation = new Quaternionf(rotation.getX(), rotation.getY(), rotation.getZ(), rotation.getW()).normalize();
        if (setPrevious) {
            this.previousPosition = currentPosition;
            this.previousRotation = new Quaternionf(currentRotation);
        }
    }

    private VoxelPoseSnapshot.PartData toSnapshot(Vec3 basePosition) {
        Vec3 pivot = currentPosition.subtract(rotate(currentRotation, centerOffsetFromOrigin));
        Vec3 relativePivot = pivot.subtract(basePosition);
        Matrix4f matrix = new Matrix4f()
                .translation((float) relativePivot.x, (float) relativePivot.y, (float) relativePivot.z)
                .rotate(currentRotation)
                .scale((float) -MODEL_SCALE, (float) -MODEL_SCALE, (float) MODEL_SCALE);
        float[] values = new float[16];
        matrix.get(values);
        return new VoxelPoseSnapshot.PartData(values);
    }

    private static Vector3f centerOffset(VoxelBodyPart part) {
        return switch (part) {
            case HEAD -> new Vector3f(0.0F, (float) (4.0D * PIXEL), 0.0F);
            case BODY -> new Vector3f(0.0F, (float) (-6.0D * PIXEL), 0.0F);
            case RIGHT_ARM -> new Vector3f((float) (1.0D * PIXEL), (float) (-4.0D * PIXEL), 0.0F);
            case LEFT_ARM -> new Vector3f((float) (-1.0D * PIXEL), (float) (-4.0D * PIXEL), 0.0F);
            case RIGHT_LEG, LEFT_LEG -> new Vector3f(0.0F, (float) (-6.0D * PIXEL), (float) (0.85D * PIXEL));
        };
    }

    private static Vec3 rotate(Quaternionf rotation, Vector3f vector) {
        Vector3f rotated = new Vector3f(vector);
        rotation.transform(rotated);
        return new Vec3(rotated.x, rotated.y, rotated.z);
    }
}
