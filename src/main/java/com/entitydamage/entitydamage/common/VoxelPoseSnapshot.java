package com.entitydamage.entitydamage.common;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;

public final class VoxelPoseSnapshot {
    private final float bodyYawDegrees;
    private final PartData[] parts;

    public VoxelPoseSnapshot(float bodyYawDegrees, PartData[] parts) {
        this.bodyYawDegrees = bodyYawDegrees;
        this.parts = Arrays.copyOf(parts, VoxelBodyPart.values().length);
    }

    public float bodyYawDegrees() {
        return bodyYawDegrees;
    }

    public PartData part(VoxelBodyPart part) {
        return parts[part.ordinal()];
    }

    public PartData[] partsCopy() {
        return Arrays.copyOf(parts, parts.length);
    }

    public static VoxelPoseSnapshot interpolate(VoxelPoseSnapshot previous, VoxelPoseSnapshot current, float partialTick) {
        if (current == null) {
            return previous;
        }
        if (previous == null) {
            return current;
        }
        float alpha = Math.max(0.0F, Math.min(1.0F, partialTick));
        PartData[] blendedParts = new PartData[VoxelBodyPart.values().length];
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            blendedParts[part.ordinal()] = PartData.interpolate(previous.part(part), current.part(part), alpha);
        }
        return new VoxelPoseSnapshot(lerpAngle(previous.bodyYawDegrees, current.bodyYawDegrees, alpha), blendedParts);
    }

    private static float lerpAngle(float start, float end, float alpha) {
        float delta = end - start;
        while (delta < -180.0F) {
            delta += 360.0F;
        }
        while (delta >= 180.0F) {
            delta -= 360.0F;
        }
        return start + delta * alpha;
    }

    public static final class PartData {
        private final float[] matrix;

        public PartData(float[] matrix) {
            if (matrix.length != 16) {
                throw new IllegalArgumentException("Expected 16 matrix values");
            }
            this.matrix = Arrays.copyOf(matrix, 16);
        }

        public float[] matrixCopy() {
            return Arrays.copyOf(matrix, matrix.length);
        }

        public TransformData transform() {
            InterpolatedTransform transform = InterpolatedTransform.fromMatrix(this.matrix);
            return new TransformData(
                    new Vector3f(transform.translation),
                    new Quaternionf(transform.rotation),
                    transform.scale
            );
        }

        private static PartData interpolate(PartData previous, PartData current, float alpha) {
            if (current == null) {
                return previous;
            }
            if (previous == null) {
                return current;
            }
            InterpolatedTransform previousTransform = InterpolatedTransform.fromMatrix(previous.matrix);
            InterpolatedTransform currentTransform = InterpolatedTransform.fromMatrix(current.matrix);
            Vector3f translation = new Vector3f(previousTransform.translation).lerp(currentTransform.translation, alpha);
            Quaternionf rotation = new Quaternionf(previousTransform.rotation).slerp(currentTransform.rotation, alpha);
            float scale = previousTransform.scale + (currentTransform.scale - previousTransform.scale) * alpha;
            Matrix4f blended = new Matrix4f()
                    .translation(translation)
                    .rotate(rotation)
                    .scale(-scale, -scale, scale);
            float[] values = new float[16];
            blended.get(values);
            return new PartData(values);
        }

        private record InterpolatedTransform(Vector3f translation, Quaternionf rotation, float scale) {
            private static InterpolatedTransform fromMatrix(float[] matrixValues) {
                Matrix4f matrix = new Matrix4f().set(matrixValues);
                Vector3f translation = matrix.getTranslation(new Vector3f());

                Vector3f rawX = new Vector3f(matrix.m00(), matrix.m01(), matrix.m02());
                Vector3f rawY = new Vector3f(matrix.m10(), matrix.m11(), matrix.m12());
                Vector3f rawZ = new Vector3f(matrix.m20(), matrix.m21(), matrix.m22());
                float scaleX = rawX.length();
                float scaleY = rawY.length();
                float scaleZ = rawZ.length();
                float scale = Math.max(1.0E-5F, (scaleX + scaleY + scaleZ) / 3.0F);

                Vector3f rotX = scaleX > 1.0E-5F ? rawX.normalize(new Vector3f()).negate() : new Vector3f(1.0F, 0.0F, 0.0F);
                Vector3f rotY = scaleY > 1.0E-5F ? rawY.normalize(new Vector3f()).negate() : new Vector3f(0.0F, 1.0F, 0.0F);
                Vector3f rotZ = scaleZ > 1.0E-5F ? rawZ.normalize(new Vector3f()) : new Vector3f(0.0F, 0.0F, 1.0F);

                Matrix3f rotationMatrix = new Matrix3f(
                        rotX.x, rotX.y, rotX.z,
                        rotY.x, rotY.y, rotY.z,
                        rotZ.x, rotZ.y, rotZ.z
                );
                Quaternionf rotation = new Quaternionf().setFromNormalized(rotationMatrix).normalize();
                return new InterpolatedTransform(translation, rotation, scale);
            }
        }

        public record TransformData(Vector3f translation, Quaternionf rotation, float scale) {
        }
    }
}
