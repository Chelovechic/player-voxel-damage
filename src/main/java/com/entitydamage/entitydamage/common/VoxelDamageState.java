package com.entitydamage.entitydamage.common;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.BitSet;
import java.util.EnumMap;
import java.util.Locale;

public final class VoxelDamageState {
    private static final double BULLET_DEPTH_SCALE = 0.14D;
    private static final double BASE_SHELL_DEPTH = 0.95D;
    private static final double BASE_FLESH_DEPTH = 0.40D;
    private static final double DEPTH_STEP = 0.92D;
    private final EnumMap<VoxelBodyPart, BitSet> shellByPart = new EnumMap<>(VoxelBodyPart.class);
    private final EnumMap<VoxelBodyPart, BitSet> fleshByPart = new EnumMap<>(VoxelBodyPart.class);
    private final EnumMap<VoxelBodyPart, BitSet> skeletonByPart = new EnumMap<>(VoxelBodyPart.class);
    private final EnumMap<VoxelBodyPart, byte[]> bloodByPart = new EnumMap<>(VoxelBodyPart.class);
    private boolean damaged;

    public VoxelDamageState() {
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            shellByPart.put(part, part.createFreshShellMask());
            fleshByPart.put(part, part.createFreshFleshMask());
            skeletonByPart.put(part, part.skeletonMask());
            bloodByPart.put(part, new byte[part.voxelCount()]);
        }
        this.damaged = false;
    }

    public BitSet shell(VoxelBodyPart part) {
        return shellByPart.get(part);
    }

    public byte[] blood(VoxelBodyPart part) {
        return bloodByPart.get(part);
    }

    public BitSet skeleton(VoxelBodyPart part) {
        return skeletonByPart.get(part);
    }

    public boolean hasDamage() {
        return damaged;
    }

    public BitSet flesh(VoxelBodyPart part) {
        return fleshByPart.get(part);
    }

    public void reset() {
        shellByPart.clear();
        fleshByPart.clear();
        skeletonByPart.clear();
        bloodByPart.clear();
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            shellByPart.put(part, part.createFreshShellMask());
            fleshByPart.put(part, part.createFreshFleshMask());
            skeletonByPart.put(part, part.skeletonMask());
            bloodByPart.put(part, new byte[part.voxelCount()]);
        }
        damaged = false;
    }

    public boolean applyImpact(
            VoxelBodyPart part,
            double voxelX,
            double voxelY,
            double voxelZ,
            double stepX,
            double stepY,
            double stepZ,
            VoxelHitResolver.HitMaterial material,
            float damageAmount
    ) {
        return applyImpact(part, voxelX, voxelY, voxelZ, stepX, stepY, stepZ, material, ImpactProfile.bullet(damageAmount));
    }

    public boolean applyImpact(
            VoxelBodyPart part,
            double voxelX,
            double voxelY,
            double voxelZ,
            double stepX,
            double stepY,
            double stepZ,
            VoxelHitResolver.HitMaterial material,
            ImpactProfile profile
    ) {
        DirectionHint hint = DirectionHint.fromImpact(part, voxelX, voxelY, voxelZ, stepX, stepY, stepZ);
        double bloodRadius = Mth.clamp(1.32D + profile.damageAmount * 0.04D + profile.bloodRadiusBonus, 1.10D, 2.65D);
        boolean changed = false;
        int impactIndex = voxelIndex(part, voxelX, voxelY, voxelZ);
        changed |= carveImpactedVoxel(part, impactIndex, material, profile);
        if (profile.shellBlastRadius > 0.0D) {
            changed |= carveBlastCrater(part, voxelX, voxelY, voxelZ, hint, profile, impactIndex);
        }
        changed |= carveFlesh(part, voxelX, voxelY, voxelZ, hint, impactIndex, material, profile);
        changed |= stainBlood(part, voxelX, voxelY, voxelZ, bloodRadius, hint, profile.damageAmount);
        if (changed) {
            damaged = true;
        }
        return changed;
    }

    public CompoundTag save() {
        CompoundTag root = new CompoundTag();
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            String key = part.name().toLowerCase(Locale.ROOT);
            root.putLongArray(key, shell(part).toLongArray());
            root.putLongArray(key + "_flesh", flesh(part).toLongArray());
            root.putLongArray(key + "_skeleton", skeleton(part).toLongArray());
            byte[] blood = blood(part);
            if (hasBlood(blood)) {
                root.putByteArray(key + "_blood", blood);
            }
        }
        return root;
    }

    public static VoxelDamageState load(CompoundTag tag) {
        VoxelDamageState state = new VoxelDamageState();
        if (tag == null) {
            return state;
        }

        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            String key = part.name().toLowerCase(Locale.ROOT);
            if (tag.contains(key)) {
                BitSet loaded = BitSet.valueOf(tag.getLongArray(key));
                BitSet shell = part.createFreshShellMask();
                shell.and(loaded);
                state.shellByPart.put(part, shell);
            }
            if (tag.contains(key + "_flesh")) {
                BitSet loadedFlesh = BitSet.valueOf(tag.getLongArray(key + "_flesh"));
                BitSet flesh = part.createFreshFleshMask();
                flesh.and(loadedFlesh);
                state.fleshByPart.put(part, flesh);
            }
            if (tag.contains(key + "_skeleton")) {
                BitSet loadedSkeleton = BitSet.valueOf(tag.getLongArray(key + "_skeleton"));
                BitSet skeleton = part.skeletonMask();
                skeleton.and(loadedSkeleton);
                state.skeletonByPart.put(part, skeleton);
            }
            if (tag.contains(key + "_blood")) {
                byte[] loadedBlood = tag.getByteArray(key + "_blood");
                byte[] blood = new byte[part.voxelCount()];
                System.arraycopy(loadedBlood, 0, blood, 0, Math.min(loadedBlood.length, blood.length));
                state.bloodByPart.put(part, blood);
            }
        }
        state.damaged = state.computeDamaged();
        return state;
    }

    private boolean computeDamaged() {
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (!part.isShellIntact(shell(part))
                    || !part.isFleshIntact(flesh(part))
                    || !part.skeletonMask().equals(skeleton(part))
                    || hasBlood(blood(part))) {
                return true;
            }
        }
        return false;
    }

    public VoxelHitResolver.HitMaterial materialAt(VoxelBodyPart part, int index) {
        if (index < 0 || index >= part.voxelCount()) {
            return VoxelHitResolver.HitMaterial.EMPTY;
        }
        if (shell(part).get(index)) {
            return VoxelHitResolver.HitMaterial.SHELL;
        }
        if (flesh(part).get(index)) {
            return VoxelHitResolver.HitMaterial.FLESH;
        }
        if (skeleton(part).get(index)) {
            return VoxelHitResolver.HitMaterial.SKELETON;
        }
        return VoxelHitResolver.HitMaterial.EMPTY;
    }

    public boolean hasSolidVoxel(VoxelBodyPart part, int index) {
        return materialAt(part, index) != VoxelHitResolver.HitMaterial.EMPTY;
    }

    public boolean restoreGradually(int steps) {
        if (steps <= 0) {
            return false;
        }
        boolean changed = false;
        int bloodBudget = Math.max(1, steps * 2);
        int fleshBudget = Math.max(1, steps);
        int shellBudget = Math.max(1, steps);
        int skeletonBudget = Math.max(0, steps / 3);

        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (bloodBudget <= 0) {
                break;
            }
            int restored = restoreBlood(part, bloodBudget);
            bloodBudget -= restored;
            changed |= restored > 0;
        }
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (fleshBudget <= 0) {
                break;
            }
            int restored = restoreMask(flesh(part), part.createFreshFleshMask(), fleshBudget);
            fleshBudget -= restored;
            changed |= restored > 0;
        }
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (shellBudget <= 0) {
                break;
            }
            int restored = restoreMask(shell(part), part.createFreshShellMask(), shellBudget);
            shellBudget -= restored;
            changed |= restored > 0;
        }
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            if (skeletonBudget <= 0) {
                break;
            }
            int restored = restoreMask(skeleton(part), part.skeletonMask(), skeletonBudget);
            skeletonBudget -= restored;
            changed |= restored > 0;
        }
        if (changed) {
            damaged = computeDamaged();
        }
        return changed;
    }

    private boolean carveImpactedVoxel(VoxelBodyPart part, int impactIndex, VoxelHitResolver.HitMaterial material, ImpactProfile profile) {
        if (impactIndex < 0) {
            return false;
        }

        if (material == VoxelHitResolver.HitMaterial.SHELL) {
            BitSet shell = shell(part);
            if (!shell.get(impactIndex)) {
                return false;
            }
            shell.clear(impactIndex);
            blood(part)[impactIndex] = 0;
            return true;
        }

        if (material == VoxelHitResolver.HitMaterial.FLESH) {
            BitSet flesh = flesh(part);
            if (!flesh.get(impactIndex)) {
                return false;
            }
            flesh.clear(impactIndex);
            return true;
        }

        if (material == VoxelHitResolver.HitMaterial.SKELETON && profile.breakSkeleton) {
            BitSet skeleton = skeleton(part);
            if (!skeleton.get(impactIndex)) {
                return false;
            }
            skeleton.clear(impactIndex);
            return true;
        }

        return false;
    }

    private boolean carveSingleVoxel(VoxelBodyPart part, double centerX, double centerY, double centerZ, DirectionHint hint) {
        BitSet shell = shell(part);
        byte[] blood = blood(part);
        int bestIndex = -1;
        double bestScore = Double.MAX_VALUE;

        for (int x = 0; x < part.sizeX(); x++) {
            for (int y = 0; y < part.sizeY(); y++) {
                for (int z = 0; z < part.sizeZ(); z++) {
                    int index = part.index(x, y, z);
                    if (!shell.get(index)) {
                        continue;
                    }

                    double dx = (x + 0.5D) - centerX;
                    double dy = (y + 0.5D) - centerY;
                    double dz = (z + 0.5D) - centerZ;
                    double distanceSq = dx * dx + dy * dy + dz * dz;
                    double faceBias = Math.max(0.0D, dx * hint.stepX + dy * hint.stepY + dz * hint.stepZ);
                    double score = distanceSq + faceBias * 0.15D;
                    if (score < bestScore) {
                        bestScore = score;
                        bestIndex = index;
                    }
                }
            }
        }

        if (bestIndex == -1) {
            return false;
        }
        shell.clear(bestIndex);
        blood[bestIndex] = 0;
        return true;
    }

    private boolean carveFlesh(
            VoxelBodyPart part,
            double centerX,
            double centerY,
            double centerZ,
            DirectionHint hint,
            int impactIndex,
            VoxelHitResolver.HitMaterial material,
            ImpactProfile profile
    ) {
        BitSet flesh = flesh(part);
        boolean changed = false;
        double startBias = material == VoxelHitResolver.HitMaterial.SHELL ? BASE_SHELL_DEPTH : BASE_FLESH_DEPTH;
        double startX = centerX + hint.stepX * startBias;
        double startY = centerY + hint.stepY * startBias;
        double startZ = centerZ + hint.stepZ * startBias;

        if (material == VoxelHitResolver.HitMaterial.EMPTY && impactIndex >= 0) {
            changed |= carveSingleVoxel(part, centerX, centerY, centerZ, hint);
        }

        if (material == VoxelHitResolver.HitMaterial.SKELETON || flesh.isEmpty()) {
            return changed;
        }

        double totalDepth = startBias + Math.max(0.0D, profile.additionalDepth);
        int layers = Math.max(1, Mth.ceil((float) (totalDepth / DEPTH_STEP)));
        if (material == VoxelHitResolver.HitMaterial.FLESH) {
            layers = Math.max(1, layers - 1);
        }

        for (int layer = 0; layer < layers; layer++) {
            double layerBias = layer * DEPTH_STEP;
            int bestIndex = findClosestVoxel(
                    flesh,
                    part,
                    startX + hint.stepX * layerBias,
                    startY + hint.stepY * layerBias,
                    startZ + hint.stepZ * layerBias,
                    hint,
                    0.65D,
                    5.8D + profile.additionalDepth * 1.4D
            );
            if (bestIndex != -1) {
                flesh.clear(bestIndex);
                changed = true;
            }
        }
        return changed;
    }

    private boolean carveBlastCrater(
            VoxelBodyPart part,
            double centerX,
            double centerY,
            double centerZ,
            DirectionHint hint,
            ImpactProfile profile,
            int impactIndex
    ) {
        BitSet shell = shell(part);
        BitSet flesh = flesh(part);
        BitSet skeleton = skeleton(part);
        byte[] blood = blood(part);
        boolean changed = false;
        double radius = profile.shellBlastRadius;
        double radiusSq = radius * radius;
        int salt = impactSalt(centerX + profile.additionalDepth, centerY, centerZ);

        for (int x = 0; x < part.sizeX(); x++) {
            for (int y = 0; y < part.sizeY(); y++) {
                for (int z = 0; z < part.sizeZ(); z++) {
                    int index = part.index(x, y, z);
                    double dx = (x + 0.5D) - centerX;
                    double dy = (y + 0.5D) - centerY;
                    double dz = (z + 0.5D) - centerZ;
                    double inward = dx * hint.stepX + dy * hint.stepY + dz * hint.stepZ;
                    if (inward < -0.55D) {
                        continue;
                    }
                    double raggedNoise = normalizedHash(part, x, y, z, salt) * 0.55D;
                    double warpedSq = dx * dx * 1.18D + dy * dy * 0.92D + dz * dz * 1.18D;
                    double allowedSq = radiusSq * (0.70D + raggedNoise);
                    if (warpedSq > allowedSq) {
                        continue;
                    }
                    if (shell.get(index)) {
                        shell.clear(index);
                        blood[index] = 0;
                        changed = true;
                    }
                    double fleshInwardLimit = radius * (0.42D + raggedNoise * 0.16D);
                    if (flesh.get(index) && (profile.hollowThrough || inward <= fleshInwardLimit)) {
                        double radialDistance = Math.sqrt(warpedSq);
                        double edgeFactor = 1.0D - Math.min(1.0D, radialDistance / Math.max(0.0001D, radius));
                        double inwardFactor = 1.0D - Math.min(1.0D, Math.max(0.0D, inward) / Math.max(0.0001D, fleshInwardLimit + 0.10D));
                        double fleshRemoval = Mth.clamp(0.18D + edgeFactor * 0.58D + inwardFactor * 0.18D + raggedNoise * 0.08D, 0.16D, 0.92D);
                        if (normalizedHash(part, x, y, z, salt + 57) <= fleshRemoval) {
                            flesh.clear(index);
                            changed = true;
                        }
                    }
                    double skeletonRadiusSq = radiusSq * (0.08D + raggedNoise * 0.04D);
                    double skeletonInwardLimit = Math.max(0.38D, radius * 0.22D);
                    if (profile.breakSkeleton && skeleton.get(index) && warpedSq <= skeletonRadiusSq && (profile.hollowThrough || inward <= skeletonInwardLimit)) {
                        skeleton.clear(index);
                        changed = true;
                    }
                    boolean solidRemaining = shell.get(index) || flesh.get(index) || skeleton.get(index);
                    if (solidRemaining && inward <= radius * 0.92D) {
                        double edgeFactor = 1.0D - Math.min(1.0D, Math.sqrt(warpedSq) / Math.max(0.0001D, radius));
                        double exposureBonus = shell.get(index) ? 0.04D : 0.20D;
                        double bloodDensity = Mth.clamp(0.34D + edgeFactor * 0.36D + exposureBonus + raggedNoise * 0.10D, 0.28D, 0.97D);
                        if (normalizedHash(part, x, y, z, salt + 91) <= bloodDensity) {
                            changed |= setBloodShade(blood, index, bloodShade(part, x, y, z, salt + 131, !shell.get(index)));
                        }
                    }
                }
            }
        }

        if (!changed && impactIndex >= 0) {
            changed |= carveImpactedVoxel(part, impactIndex, VoxelHitResolver.HitMaterial.SHELL, profile);
        }
        return changed;
    }

    private static int voxelIndex(VoxelBodyPart part, double voxelX, double voxelY, double voxelZ) {
        int x = Mth.clamp(Mth.floor(voxelX), 0, part.sizeX() - 1);
        int y = Mth.clamp(Mth.floor(voxelY), 0, part.sizeY() - 1);
        int z = Mth.clamp(Mth.floor(voxelZ), 0, part.sizeZ() - 1);
        return part.index(x, y, z);
    }

    private boolean stainBlood(
            VoxelBodyPart part,
            double centerX,
            double centerY,
            double centerZ,
            double bloodRadius,
            DirectionHint hint,
            float damageAmount
    ) {
        BitSet shell = shell(part);
        BitSet flesh = flesh(part);
        BitSet skeleton = skeleton(part);
        byte[] blood = blood(part);
        boolean changed = false;
        double innerRadius = Math.max(0.78D, bloodRadius - 0.72D);
        double outerRadius = bloodRadius;
        double innerSq = innerRadius * innerRadius;
        double outerSq = outerRadius * outerRadius;
        int salt = impactSalt(centerX, centerY, centerZ);

        for (int x = 0; x < part.sizeX(); x++) {
            for (int y = 0; y < part.sizeY(); y++) {
                for (int z = 0; z < part.sizeZ(); z++) {
                    int index = part.index(x, y, z);
                    boolean shellVoxel = shell.get(index);
                    boolean fleshVoxel = flesh.get(index);
                    boolean skeletonVoxel = skeleton.get(index);
                    if (!shellVoxel && !fleshVoxel && !skeletonVoxel) {
                        continue;
                    }

                    double dx = (x + 0.5D) - centerX;
                    double dy = (y + 0.5D) - centerY;
                    double dz = (z + 0.5D) - centerZ;
                    double distanceSq = dx * dx + dy * dy + dz * dz;
                    if (distanceSq < innerSq || distanceSq > outerSq) {
                        continue;
                    }

                    double inwardDistance = Math.max(0.0D, dx * hint.stepX + dy * hint.stepY + dz * hint.stepZ);
                    if (inwardDistance > 1.10D) {
                        continue;
                    }

                    double ringFactor = 1.0D - (Math.sqrt(distanceSq) - innerRadius) / Math.max(0.0001D, outerRadius - innerRadius);
                    double density = Mth.clamp(
                            (shellVoxel ? 0.48D : 0.58D)
                                    + ringFactor * 0.40D
                                    - inwardDistance * 0.07D
                                    + (fleshVoxel ? 0.04D : 0.0D)
                                    + (skeletonVoxel ? 0.10D : 0.0D),
                            0.30D,
                            0.96D
                    );
                    if (normalizedHash(part, x, y, z, salt) > density) {
                        continue;
                    }

                    changed |= setBloodShade(blood, index, bloodShade(part, x, y, z, salt + 31, !shellVoxel));
                }
            }
        }

        return changed;
    }

    private static boolean setBloodShade(byte[] blood, int index, byte shade) {
        if (blood[index] == shade) {
            return false;
        }
        blood[index] = shade;
        return true;
    }

    private static byte bloodShade(VoxelBodyPart part, int x, int y, int z, int salt, boolean vivid) {
        int variant = Math.floorMod(hash(part, x, y, z, salt), vivid ? 3 : 4);
        return (byte) (vivid ? Math.min(4, 2 + variant) : 1 + variant);
    }

    private static int findClosestVoxel(
            BitSet mask,
            VoxelBodyPart part,
            double centerX,
            double centerY,
            double centerZ,
            DirectionHint hint,
            double inwardBias,
            double maxDistanceSq
    ) {
        int bestIndex = -1;
        double bestScore = Double.MAX_VALUE;

        for (int x = 0; x < part.sizeX(); x++) {
            for (int y = 0; y < part.sizeY(); y++) {
                for (int z = 0; z < part.sizeZ(); z++) {
                    int index = part.index(x, y, z);
                    if (!mask.get(index)) {
                        continue;
                    }

                    double dx = (x + 0.5D) - centerX;
                    double dy = (y + 0.5D) - centerY;
                    double dz = (z + 0.5D) - centerZ;
                    double distanceSq = dx * dx + dy * dy + dz * dz;
                    if (distanceSq > maxDistanceSq) {
                        continue;
                    }

                    double inwardDistance = dx * hint.stepX + dy * hint.stepY + dz * hint.stepZ;
                    if (inwardDistance < -0.35D) {
                        continue;
                    }

                    double score = distanceSq - inwardDistance * inwardBias;
                    if (score < bestScore) {
                        bestScore = score;
                        bestIndex = index;
                    }
                }
            }
        }
        return bestIndex;
    }

    private static boolean hasBlood(byte[] blood) {
        for (byte shade : blood) {
            if (shade != 0) {
                return true;
            }
        }
        return false;
    }

    private static int impactSalt(double x, double y, double z) {
        int ix = Mth.floor(x * 3.0D);
        int iy = Mth.floor(y * 3.0D);
        int iz = Mth.floor(z * 3.0D);
        return ix * 7349 + iy * 9151 + iz * 1231;
    }

    private static double normalizedHash(VoxelBodyPart part, int x, int y, int z, int salt) {
        return (hash(part, x, y, z, salt) & Integer.MAX_VALUE) / (double) Integer.MAX_VALUE;
    }

    private static int hash(VoxelBodyPart part, int x, int y, int z, int salt) {
        int value = part.ordinal() * 0x45D9F3B + x * 734287 + y * 912271 + z * 438289 + salt;
        value ^= value >>> 16;
        value *= 0x45D9F3B;
        value ^= value >>> 15;
        return value;
    }

    private int restoreBlood(VoxelBodyPart part, int limit) {
        if (limit <= 0) {
            return 0;
        }
        byte[] blood = blood(part);
        int restored = 0;
        for (int index = 0; index < blood.length && restored < limit; index++) {
            if (blood[index] == 0) {
                continue;
            }
            blood[index] = 0;
            restored++;
        }
        return restored;
    }

    private static int restoreMask(BitSet current, BitSet pristine, int limit) {
        if (limit <= 0) {
            return 0;
        }
        int restored = 0;
        for (int index = pristine.nextSetBit(0); index >= 0 && restored < limit; index = pristine.nextSetBit(index + 1)) {
            if (current.get(index)) {
                continue;
            }
            current.set(index);
            restored++;
        }
        return restored;
    }

    private record DirectionHint(double stepX, double stepY, double stepZ) {
        static DirectionHint fromImpact(VoxelBodyPart part, double x, double y, double z, double stepX, double stepY, double stepZ) {
            double magnitudeSq = stepX * stepX + stepY * stepY + stepZ * stepZ;
            if (magnitudeSq > 1.0E-6D) {
                return dominant(stepX, stepY, stepZ);
            }
            return fromNearestFace(part, x, y, z);
        }

        private static DirectionHint dominant(double x, double y, double z) {
            double absX = Math.abs(x);
            double absY = Math.abs(y);
            double absZ = Math.abs(z);
            if (absX >= absY && absX >= absZ) {
                return new DirectionHint(Math.signum(x), 0.0D, 0.0D);
            }
            if (absY >= absZ) {
                return new DirectionHint(0.0D, Math.signum(y), 0.0D);
            }
            return new DirectionHint(0.0D, 0.0D, Math.signum(z));
        }

        static DirectionHint fromNearestFace(VoxelBodyPart part, double x, double y, double z) {
            double minX = x;
            double maxX = part.sizeX() - x;
            double minY = y;
            double maxY = part.sizeY() - y;
            double minZ = z;
            double maxZ = part.sizeZ() - z;

            double min = minX;
            DirectionHint best = new DirectionHint(1.0D, 0.0D, 0.0D);

            if (maxX < min) {
                min = maxX;
                best = new DirectionHint(-1.0D, 0.0D, 0.0D);
            }
            if (minY < min) {
                min = minY;
                best = new DirectionHint(0.0D, 1.0D, 0.0D);
            }
            if (maxY < min) {
                min = maxY;
                best = new DirectionHint(0.0D, -1.0D, 0.0D);
            }
            if (minZ < min) {
                min = minZ;
                best = new DirectionHint(0.0D, 0.0D, 1.0D);
            }
            if (maxZ < min) {
                best = new DirectionHint(0.0D, 0.0D, -1.0D);
            }
            return best;
        }
    }

    public record ImpactProfile(
            float damageAmount,
            double additionalDepth,
            double bloodRadiusBonus,
            double shellBlastRadius,
            boolean hollowThrough,
            boolean breakSkeleton
    ) {
        public static ImpactProfile bullet(float damageAmount) {
            return new ImpactProfile(damageAmount, Math.max(0.0D, damageAmount) * BULLET_DEPTH_SCALE, 0.0D, 0.0D, false, false);
        }

        public static ImpactProfile blunt(float damageAmount, double additionalDepth, double bloodRadiusBonus) {
            return new ImpactProfile(damageAmount, Math.max(0.0D, additionalDepth), bloodRadiusBonus, 0.0D, false, false);
        }

        public static ImpactProfile explosive(float damageAmount, double additionalDepth, double shellBlastRadius, boolean hollowThrough) {
            return explosive(damageAmount, additionalDepth, shellBlastRadius, hollowThrough, false);
        }

        public static ImpactProfile explosive(float damageAmount, double additionalDepth, double shellBlastRadius, boolean hollowThrough, boolean breakSkeleton) {
            return new ImpactProfile(damageAmount, Math.max(0.0D, additionalDepth), 0.48D, Math.max(0.0D, shellBlastRadius), hollowThrough, breakSkeleton);
        }
    }
}
