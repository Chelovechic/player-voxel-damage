package com.entitydamage.entitydamage.common.physx;

import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelPoseSnapshot;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import physx.PxTopLevelFunctions;
import physx.common.PxQuat;
import physx.common.PxTransform;
import physx.common.PxVec3;
import physx.extensions.PxD6AxisEnum;
import physx.extensions.PxD6Joint;
import physx.extensions.PxD6MotionEnum;
import physx.extensions.PxJoint;
import physx.extensions.PxJointAngularLimitPair;
import physx.extensions.PxJointLimitCone;
import physx.extensions.PxRigidBodyExt;
import physx.extensions.PxSpring;
import physx.geometry.PxBoxGeometry;
import physx.physics.PxConstraintFlagEnum;
import physx.physics.PxFilterData;
import physx.physics.PxForceModeEnum;
import physx.physics.PxRigidBodyFlagEnum;
import physx.physics.PxRigidDynamic;
import physx.physics.PxShape;
import physx.physics.PxShapeFlagEnum;
import physx.physics.PxShapeFlags;

import java.util.ArrayList;
import java.util.List;

public final class PlayerRagdollRig implements PhysicsBoundsProvider {
    public static final double MODEL_SCALE = 0.9375D;
    private static final double PIXEL = MODEL_SCALE / 16.0D;
    private static final int DYNAMIC_GROUP = 2;
    private static final int DYNAMIC_MASK = 23;
    private static final float INITIAL_DENSITY = 0.55F;
    private static final float CONTACT_REPORT_THRESHOLD = 0.25F;
    private static final float JOINT_LIMIT_RADIANS = (float) Math.toRadians(78.0D);
    private static final float JOINT_SPRING_STIFFNESS = 7.2F;
    private static final float JOINT_SPRING_DAMPING = 2.1F;
    private static final float DRY_LINEAR_DAMPING = 0.35F;
    private static final float DRY_ANGULAR_DAMPING = 0.55F;
    private static final float SLEEP_THRESHOLD = -1.0F;
    private static final float BODY_ORIGIN_Y = 1.35F;
    private static final Vector3f BODY_CENTER_OFFSET = new Vector3f(0.0F, (float) (-6.0D * PIXEL), 0.0F);
    private static final Vector3f HEAD_CENTER_OFFSET = new Vector3f(0.0F, (float) (4.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_ARM_CENTER_OFFSET = new Vector3f((float) (1.0D * PIXEL), (float) (-4.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_ARM_CENTER_OFFSET = new Vector3f((float) (-1.0D * PIXEL), (float) (-4.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_ARM_CENTER_OFFSET_SLIM = new Vector3f((float) (0.5D * PIXEL), (float) (-4.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_ARM_CENTER_OFFSET_SLIM = new Vector3f((float) (-0.5D * PIXEL), (float) (-4.0D * PIXEL), 0.0F);
    private static final Vector3f LEG_CENTER_OFFSET = new Vector3f(0.0F, (float) (-6.0D * PIXEL), (float) (0.85D * PIXEL));
    private static final Vector3f HEAD_JOINT_BODY = new Vector3f(0.0F, (float) (6.0D * PIXEL), 0.0F);
    private static final Vector3f HEAD_JOINT_HEAD = new Vector3f(0.0F, (float) (-4.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_SHOULDER_BODY = new Vector3f((float) (5.45D * PIXEL), (float) (4.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_SHOULDER_BODY = new Vector3f((float) (-5.45D * PIXEL), (float) (4.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_SHOULDER_BODY_SLIM = new Vector3f((float) (5.35D * PIXEL), (float) (3.5D * PIXEL), 0.0F);
    private static final Vector3f LEFT_SHOULDER_BODY_SLIM = new Vector3f((float) (-5.35D * PIXEL), (float) (3.5D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_SHOULDER_ARM = new Vector3f((float) (-1.0D * PIXEL), (float) (4.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_SHOULDER_ARM = new Vector3f((float) (1.0D * PIXEL), (float) (4.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_SHOULDER_ARM_SLIM = new Vector3f((float) (-0.5D * PIXEL), (float) (4.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_SHOULDER_ARM_SLIM = new Vector3f((float) (0.5D * PIXEL), (float) (4.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_HIP_BODY = new Vector3f((float) (1.9D * PIXEL), (float) (-6.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_HIP_BODY = new Vector3f((float) (-1.9D * PIXEL), (float) (-6.0D * PIXEL), 0.0F);
    private static final Vector3f HIP_LEG = new Vector3f(0.0F, (float) (6.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_ARM_ORIGIN_OFFSET = new Vector3f((float) (5.6D * PIXEL), (float) (-2.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_ARM_ORIGIN_OFFSET = new Vector3f((float) (-5.6D * PIXEL), (float) (-2.0D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_ARM_ORIGIN_OFFSET_SLIM = new Vector3f((float) (5.45D * PIXEL), (float) (-2.5D * PIXEL), 0.0F);
    private static final Vector3f LEFT_ARM_ORIGIN_OFFSET_SLIM = new Vector3f((float) (-5.45D * PIXEL), (float) (-2.5D * PIXEL), 0.0F);
    private static final Vector3f RIGHT_LEG_ORIGIN_OFFSET = new Vector3f((float) (1.9D * PIXEL), (float) (-12.0D * PIXEL), 0.0F);
    private static final Vector3f LEFT_LEG_ORIGIN_OFFSET = new Vector3f((float) (-1.9D * PIXEL), (float) (-12.0D * PIXEL), 0.0F);
    private final boolean slim;
    private final RagdollPhysicsWorld world;
    private final List<PxJoint> joints = new ArrayList<>();
    private PartState body;
    private PartState head;
    private PartState rightArm;
    private PartState leftArm;
    private PartState rightLeg;
    private PartState leftLeg;

    public PlayerRagdollRig(RagdollPhysicsWorld world, boolean slim, Vec3 feetPosition, float bodyYawDegrees, boolean crouching, Vec3 initialVelocity) {
        this.world = world;
        this.slim = slim;
        spawn(feetPosition, bodyYawDegrees, crouching, initialVelocity);
    }

    public void beginTick() {
        for (PartState part : parts()) {
            part.beginTick();
        }
    }

    public void captureCurrentState() {
        for (PartState part : parts()) {
            part.captureCurrent(false);
        }
    }

    public AABB physicsBounds() {
        PartState root = firstActivePart();
        if (root == null) {
            return AABB.ofSize(Vec3.ZERO, 0.2D, 0.2D, 0.2D);
        }
        AABB bounds = AABB.ofSize(root.currentPosition, root.spec.width, root.spec.height, root.spec.depth);
        for (PartState part : parts()) {
            bounds = bounds.minmax(AABB.ofSize(part.currentPosition, part.spec.width, part.spec.height, part.spec.depth));
        }
        return bounds.inflate(0.12D);
    }

    public Vec3 entitySyncPosition() {
        AABB bounds = physicsBounds();
        PartState root = body != null && body.active ? body : firstActivePart();
        if (root == null) {
            return new Vec3(bounds.getCenter().x, bounds.minY, bounds.getCenter().z);
        }
        return new Vec3(root.currentPosition.x, bounds.minY, root.currentPosition.z);
    }

    public Vec3 entitySyncVelocity() {
        PartState root = body != null && body.active ? body : firstActivePart();
        return root != null ? root.currentPosition.subtract(root.previousPosition) : Vec3.ZERO;
    }

    public float bodyYawDegrees() {
        if (body == null || !body.active) {
            return 0.0F;
        }
        Vec3 forward = rotate(body.currentRotation, new Vector3f(0.0F, 0.0F, -1.0F));
        if (forward.horizontalDistanceSqr() < 1.0E-6D) {
            return 0.0F;
        }
        return (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
    }

    public VoxelPoseSnapshot captureSnapshot(Vec3 basePosition) {
        VoxelPoseSnapshot.PartData[] parts = new VoxelPoseSnapshot.PartData[VoxelBodyPart.values().length];
        if (body != null && body.active) {
            parts[VoxelBodyPart.BODY.ordinal()] = body.toSnapshot(basePosition);
        }
        if (head != null && head.active) {
            parts[VoxelBodyPart.HEAD.ordinal()] = head.toSnapshot(basePosition);
        }
        if (rightArm != null && rightArm.active) {
            parts[VoxelBodyPart.RIGHT_ARM.ordinal()] = rightArm.toSnapshot(basePosition);
        }
        if (leftArm != null && leftArm.active) {
            parts[VoxelBodyPart.LEFT_ARM.ordinal()] = leftArm.toSnapshot(basePosition);
        }
        if (rightLeg != null && rightLeg.active) {
            parts[VoxelBodyPart.RIGHT_LEG.ordinal()] = rightLeg.toSnapshot(basePosition);
        }
        if (leftLeg != null && leftLeg.active) {
            parts[VoxelBodyPart.LEFT_LEG.ordinal()] = leftLeg.toSnapshot(basePosition);
        }
        return new VoxelPoseSnapshot(bodyYawDegrees(), parts);
    }

    public boolean detach(VoxelBodyPart part) {
        if (part == VoxelBodyPart.BODY) {
            return false;
        }
        PartState state = partState(part);
        if (state == null || !state.active) {
            return false;
        }
        if (state.connectedJoint != null) {
            joints.remove(state.connectedJoint);
            state.connectedJoint.release();
            state.connectedJoint = null;
        }
        world.removeActor(state.actor);
        state.actor.release();
        state.active = false;
        return true;
    }

    public void applyImpactImpulse(Vec3 hitPos, Vec3 velocity, float amount, boolean bodyBiased) {
        PartState best = bodyBiased ? body : nearestPart(hitPos);
        if (best == null) {
            return;
        }
        Vec3 direction = velocity.lengthSqr() > 1.0E-6D ? velocity.normalize() : new Vec3(0.0D, 0.3D, 0.0D);
        double speed = Math.min(velocity.length(), bodyBiased ? 1.5D : 4.0D);
        double strength = bodyBiased
                ? Mth.clamp(0.025D + speed * 0.035D + Math.min(amount, 8.0F) * 0.0025D, 0.03D, 0.09D)
                : Mth.clamp(0.03D + speed * 0.025D + Math.min(amount, 12.0F) * 0.002D, 0.035D, 0.14D);
        addImpulse(best, direction.scale(strength));
        if (!bodyBiased && best != body) {
            addImpulse(body, direction.scale(strength * 0.2D));
        }
    }

    public void applyExplosionImpulse(Vec3 center, float strength) {
        double verticalLift = Math.min(0.32D, 0.06D + strength * 0.04D);
        for (PartState part : parts()) {
            Vec3 direction = part.currentPosition.subtract(center);
            if (direction.lengthSqr() < 1.0E-6D) {
                direction = new Vec3(0.0D, 1.0D, 0.0D);
            }
            double distance = Math.max(0.25D, direction.length());
            Vec3 radial = direction.normalize();
            double partMultiplier;
            if (part == body) {
                partMultiplier = 1.18D;
            } else if (part == rightLeg || part == leftLeg) {
                partMultiplier = 1.30D;
            } else if (part == head) {
                partMultiplier = 1.14D;
            } else {
                partMultiplier = 1.0D;
            }
            double impulseStrength = Mth.clamp(strength * partMultiplier / (distance * 0.95D), 0.09D, 0.34D);
            Vec3 impulse = radial.scale(impulseStrength).add(0.0D, verticalLift * partMultiplier, 0.0D);
            addImpulse(part, impulse);
        }
    }

    public void destroy() {
        for (PxJoint joint : joints) {
            joint.release();
        }
        joints.clear();
        for (PartState part : parts()) {
            world.removeActor(part.actor);
            part.actor.release();
        }
    }

    private void spawn(Vec3 feetPosition, float bodyYawDegrees, boolean crouching, Vec3 initialVelocity) {
        Quaternionf rotation = new Quaternionf().rotateY((180.0F - bodyYawDegrees) * Mth.DEG_TO_RAD);
        Vec3 bodyOrigin = bodyOrigin(feetPosition, crouching);
        Vec3 velocity = initialVelocity != null ? initialVelocity.scale(20.0D) : Vec3.ZERO;

        body = createPart(PartSpec.body(), bodyOrigin, rotation);
        head = createPart(PartSpec.head(), bodyOrigin, rotation);
        rightArm = createPart(
                slim ? PartSpec.rightArmSlim() : PartSpec.rightArm(),
                bodyOrigin.add(rotate(rotation, slim ? RIGHT_ARM_ORIGIN_OFFSET_SLIM : RIGHT_ARM_ORIGIN_OFFSET)),
                rotation
        );
        leftArm = createPart(
                slim ? PartSpec.leftArmSlim() : PartSpec.leftArm(),
                bodyOrigin.add(rotate(rotation, slim ? LEFT_ARM_ORIGIN_OFFSET_SLIM : LEFT_ARM_ORIGIN_OFFSET)),
                rotation
        );
        rightLeg = createPart(PartSpec.rightLeg(), bodyOrigin.add(rotate(rotation, RIGHT_LEG_ORIGIN_OFFSET)), rotation);
        leftLeg = createPart(PartSpec.leftLeg(), bodyOrigin.add(rotate(rotation, LEFT_LEG_ORIGIN_OFFSET)), rotation);

        createJoint(body, head, HEAD_JOINT_BODY, HEAD_JOINT_HEAD);
        createJoint(body, rightArm, slim ? RIGHT_SHOULDER_BODY_SLIM : RIGHT_SHOULDER_BODY, slim ? RIGHT_SHOULDER_ARM_SLIM : RIGHT_SHOULDER_ARM);
        createJoint(body, leftArm, slim ? LEFT_SHOULDER_BODY_SLIM : LEFT_SHOULDER_BODY, slim ? LEFT_SHOULDER_ARM_SLIM : LEFT_SHOULDER_ARM);
        createJoint(body, rightLeg, RIGHT_HIP_BODY, HIP_LEG);
        createJoint(body, leftLeg, LEFT_HIP_BODY, HIP_LEG);

        applyLinearVelocity(velocity);
        for (PartState part : parts()) {
            part.captureCurrent(true);
        }
    }

    private void createJoint(PartState parent, PartState child, Vector3f parentLocalPoint, Vector3f childLocalPoint) {
        PxVec3 parentPoint = new PxVec3(parentLocalPoint.x, parentLocalPoint.y, parentLocalPoint.z);
        PxQuat parentRotation = new PxQuat(0.0F, 0.0F, 0.0F, 1.0F);
        PxTransform parentTransform = new PxTransform(parentPoint, parentRotation);
        PxVec3 childPoint = new PxVec3(childLocalPoint.x, childLocalPoint.y, childLocalPoint.z);
        PxQuat childRotation = new PxQuat(0.0F, 0.0F, 0.0F, 1.0F);
        PxTransform childTransform = new PxTransform(childPoint, childRotation);
        PxD6Joint joint = PxTopLevelFunctions.D6JointCreate(EntityDamagePhysX.physics(), parent.actor, parentTransform, child.actor, childTransform);
        joint.setMotion(PxD6AxisEnum.eTWIST, PxD6MotionEnum.eLIMITED);
        joint.setMotion(PxD6AxisEnum.eSWING1, PxD6MotionEnum.eLIMITED);
        joint.setMotion(PxD6AxisEnum.eSWING2, PxD6MotionEnum.eLIMITED);
        joint.setConstraintFlag(PxConstraintFlagEnum.eCOLLISION_ENABLED, false);

        PxSpring spring = new PxSpring(JOINT_SPRING_STIFFNESS, JOINT_SPRING_DAMPING);
        PxJointLimitCone swingLimit = new PxJointLimitCone(JOINT_LIMIT_RADIANS, JOINT_LIMIT_RADIANS, spring);
        PxJointAngularLimitPair twistLimit = new PxJointAngularLimitPair(-JOINT_LIMIT_RADIANS, JOINT_LIMIT_RADIANS, spring);
        joint.setSwingLimit(swingLimit);
        joint.setTwistLimit(twistLimit);
        joints.add(joint);
        child.connectedJoint = joint;

        swingLimit.destroy();
        twistLimit.destroy();
        spring.destroy();
        childTransform.destroy();
        childRotation.destroy();
        childPoint.destroy();
        parentTransform.destroy();
        parentRotation.destroy();
        parentPoint.destroy();
    }

    private PartState createPart(PartSpec spec, Vec3 originPivot, Quaternionf rotation) {
        Vec3 center = originPivot.add(rotate(rotation, spec.centerOffsetFromOrigin));
        PxVec3 pxCenter = new PxVec3((float) center.x, (float) center.y, (float) center.z);
        PxQuat pxRotation = new PxQuat(rotation.x, rotation.y, rotation.z, rotation.w);
        PxTransform transform = new PxTransform(pxCenter, pxRotation);
        PxShapeFlags shapeFlags = new PxShapeFlags((byte) (PxShapeFlagEnum.eSIMULATION_SHAPE.value | PxShapeFlagEnum.eSCENE_QUERY_SHAPE.value));
        PxBoxGeometry geometry = new PxBoxGeometry((float) (spec.width * 0.5D), (float) (spec.height * 0.5D), (float) (spec.depth * 0.5D));
        PxShape shape = EntityDamagePhysX.physics().createShape(geometry, EntityDamagePhysX.material(), true, shapeFlags);
        PxFilterData filterData = new PxFilterData(DYNAMIC_GROUP, DYNAMIC_MASK, 0, 0);
        shape.setSimulationFilterData(filterData);
        shape.setQueryFilterData(filterData);
        shape.setContactOffset(0.08F);
        shape.setRestOffset(0.0F);

        PxRigidDynamic actor = EntityDamagePhysX.physics().createRigidDynamic(transform);
        actor.attachShape(shape);
        shape.release();
        PxRigidBodyExt.updateMassAndInertia(actor, INITIAL_DENSITY);
        actor.setRigidBodyFlag(PxRigidBodyFlagEnum.eENABLE_CCD, true);
        actor.setMinCCDAdvanceCoefficient(0.15F);
        actor.setMaxDepenetrationVelocity(2.5F);
        actor.setSolverIterationCounts(14, 5);
        actor.setSleepThreshold(SLEEP_THRESHOLD);
        actor.setLinearDamping(DRY_LINEAR_DAMPING);
        actor.setAngularDamping(DRY_ANGULAR_DAMPING);
        actor.setContactReportThreshold(CONTACT_REPORT_THRESHOLD);
        world.addActor(actor);

        filterData.destroy();
        geometry.destroy();
        shapeFlags.destroy();
        transform.destroy();
        pxRotation.destroy();
        pxCenter.destroy();
        return new PartState(spec, actor);
    }

    private void applyLinearVelocity(Vec3 velocity) {
        for (PartState part : parts()) {
            PxVec3 pxVelocity = new PxVec3((float) velocity.x, (float) velocity.y, (float) velocity.z);
            part.actor.setLinearVelocity(pxVelocity, true);
            pxVelocity.destroy();
        }
    }

    private PartState nearestPart(Vec3 hitPos) {
        PartState best = null;
        double bestDistance = Double.MAX_VALUE;
        for (PartState part : parts()) {
            double distance = part.currentPosition.distanceToSqr(hitPos);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = part;
            }
        }
        return best;
    }

    private static void addImpulse(PartState part, Vec3 impulse) {
        if (part == null || !part.active) {
            return;
        }
        PxVec3 pxImpulse = new PxVec3((float) impulse.x, (float) impulse.y, (float) impulse.z);
        part.actor.addForce(pxImpulse, PxForceModeEnum.eIMPULSE);
        pxImpulse.destroy();
    }

    private List<PartState> parts() {
        List<PartState> parts = new ArrayList<>(6);
        if (body != null && body.active) {
            parts.add(body);
        }
        if (head != null && head.active) {
            parts.add(head);
        }
        if (rightArm != null && rightArm.active) {
            parts.add(rightArm);
        }
        if (leftArm != null && leftArm.active) {
            parts.add(leftArm);
        }
        if (rightLeg != null && rightLeg.active) {
            parts.add(rightLeg);
        }
        if (leftLeg != null && leftLeg.active) {
            parts.add(leftLeg);
        }
        return parts;
    }

    private PartState partState(VoxelBodyPart part) {
        return switch (part) {
            case HEAD -> head;
            case BODY -> body;
            case RIGHT_ARM -> rightArm;
            case LEFT_ARM -> leftArm;
            case RIGHT_LEG -> rightLeg;
            case LEFT_LEG -> leftLeg;
        };
    }

    private PartState firstActivePart() {
        for (PartState part : parts()) {
            return part;
        }
        return null;
    }

    private static Vec3 bodyOrigin(Vec3 feetPosition, boolean crouching) {
        double y = feetPosition.y + BODY_ORIGIN_Y;
        if (crouching) {
            y -= 2.0D * PIXEL;
        }
        return new Vec3(feetPosition.x, y, feetPosition.z);
    }

    private static Vec3 rotate(Quaternionf rotation, Vector3f vector) {
        Vector3f rotated = new Vector3f(vector);
        rotation.transform(rotated);
        return new Vec3(rotated.x, rotated.y, rotated.z);
    }

    private static final class PartState {
        private final PartSpec spec;
        private final PxRigidDynamic actor;
        private boolean active = true;
        private PxJoint connectedJoint;
        private Vec3 previousPosition = Vec3.ZERO;
        private Vec3 currentPosition = Vec3.ZERO;
        private Quaternionf previousRotation = new Quaternionf();
        private Quaternionf currentRotation = new Quaternionf();

        private PartState(PartSpec spec, PxRigidDynamic actor) {
            this.spec = spec;
            this.actor = actor;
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

        private void beginTick() {
            this.previousPosition = currentPosition;
            this.previousRotation = new Quaternionf(currentRotation);
        }

        private VoxelPoseSnapshot.PartData toSnapshot(Vec3 basePosition) {
            Vec3 pivot = currentPosition.subtract(rotate(currentRotation, spec.centerOffsetFromOrigin));
            Vec3 relativePivot = pivot.subtract(basePosition);
            Matrix4f matrix = new Matrix4f()
                    .translation((float) relativePivot.x, (float) relativePivot.y, (float) relativePivot.z)
                    .rotate(currentRotation)
                    .scale((float) -MODEL_SCALE, (float) -MODEL_SCALE, (float) MODEL_SCALE);
            float[] values = new float[16];
            matrix.get(values);
            return new VoxelPoseSnapshot.PartData(values);
        }
    }

    private record PartSpec(double width, double height, double depth, Vector3f centerOffsetFromOrigin) {
        private static PartSpec body() {
            return new PartSpec(8.0D * PIXEL, 12.0D * PIXEL, 4.0D * PIXEL, BODY_CENTER_OFFSET);
        }

        private static PartSpec head() {
            return new PartSpec(8.0D * PIXEL, 8.0D * PIXEL, 8.0D * PIXEL, HEAD_CENTER_OFFSET);
        }

        private static PartSpec rightArm() {
            return new PartSpec(3.7D * PIXEL, 12.0D * PIXEL, 3.9D * PIXEL, RIGHT_ARM_CENTER_OFFSET);
        }

        private static PartSpec leftArm() {
            return new PartSpec(3.7D * PIXEL, 12.0D * PIXEL, 3.9D * PIXEL, LEFT_ARM_CENTER_OFFSET);
        }

        private static PartSpec rightArmSlim() {
            return new PartSpec(2.8D * PIXEL, 12.0D * PIXEL, 3.8D * PIXEL, RIGHT_ARM_CENTER_OFFSET_SLIM);
        }

        private static PartSpec leftArmSlim() {
            return new PartSpec(2.8D * PIXEL, 12.0D * PIXEL, 3.8D * PIXEL, LEFT_ARM_CENTER_OFFSET_SLIM);
        }

        private static PartSpec rightLeg() {
            return new PartSpec(4.0D * PIXEL, 12.0D * PIXEL, 4.0D * PIXEL, LEG_CENTER_OFFSET);
        }

        private static PartSpec leftLeg() {
            return new PartSpec(4.0D * PIXEL, 12.0D * PIXEL, 4.0D * PIXEL, LEG_CENTER_OFFSET);
        }
    }
}
