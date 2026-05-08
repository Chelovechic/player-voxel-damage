package com.entitydamage.entitydamage.common;

import java.util.BitSet;

public enum VoxelBodyPart {
    HEAD(8, 8, 8, -4, -8, -4, -0.25, 1.50, -0.25, 0.25, 2.00, 0.25, 0xE3BC97),
    BODY(8, 12, 4, -4, 0, -2, -0.25, 0.75, -0.125, 0.25, 1.50, 0.125, 0x566F88),
    RIGHT_ARM(4, 12, 4, -3, -2, -2, -0.50, 0.75, -0.125, -0.25, 1.50, 0.125, 0xE3BC97),
    LEFT_ARM(4, 12, 4, -1, -2, -2, 0.25, 0.75, -0.125, 0.50, 1.50, 0.125, 0xE3BC97),
    RIGHT_LEG(4, 12, 4, -2, 0, -2, -0.25, 0.00, -0.125, 0.00, 0.75, 0.125, 0x33404B),
    LEFT_LEG(4, 12, 4, -2, 0, -2, 0.00, 0.00, -0.125, 0.25, 0.75, 0.125, 0x33404B);

    public static final int BONE_COLOR = 0xEEE8DD;
    public static final double VOXEL_BLOCK_SIZE = 1.0D / 16.0D;

    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int renderMinX;
    private final int renderMinY;
    private final int renderMinZ;
    private final double hitMinX;
    private final double hitMinY;
    private final double hitMinZ;
    private final double hitMaxX;
    private final double hitMaxY;
    private final double hitMaxZ;
    private final int shellColor;
    private final BitSet defaultShellMask;
    private final BitSet defaultFleshMask;
    private final BitSet skeletonMask;
    private final int[] skeletonColors;

    VoxelBodyPart(
            int sizeX,
            int sizeY,
            int sizeZ,
            int renderMinX,
            int renderMinY,
            int renderMinZ,
            double hitMinX,
            double hitMinY,
            double hitMinZ,
            double hitMaxX,
            double hitMaxY,
            double hitMaxZ,
            int shellColor
    ) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.renderMinX = renderMinX;
        this.renderMinY = renderMinY;
        this.renderMinZ = renderMinZ;
        this.hitMinX = hitMinX;
        this.hitMinY = hitMinY;
        this.hitMinZ = hitMinZ;
        this.hitMaxX = hitMaxX;
        this.hitMaxY = hitMaxY;
        this.hitMaxZ = hitMaxZ;
        this.shellColor = shellColor;
        this.defaultShellMask = createShellMask();
        BitSet resolvedSkeletonMask;
        int[] resolvedSkeletonColors;
        VoxelSkeletonData loadedSkeleton = BbModelVoxelLoader.loadSkeleton(this);
        if (loadedSkeleton != null && !loadedSkeleton.mask().isEmpty()) {
            resolvedSkeletonMask = loadedSkeleton.maskCopy();
            resolvedSkeletonColors = normalizeSkeletonColors(loadedSkeleton.colorsCopy(), resolvedSkeletonMask, BONE_COLOR);
        } else {
            resolvedSkeletonMask = createSkeletonMask();
            resolvedSkeletonColors = createSkeletonColors(resolvedSkeletonMask, BONE_COLOR);
        }
        if (resolvedSkeletonColors == null || resolvedSkeletonColors.length < voxelCount()) {
            resolvedSkeletonColors = createSkeletonColors(resolvedSkeletonMask, BONE_COLOR);
        }
        this.skeletonMask = resolvedSkeletonMask;
        this.skeletonColors = resolvedSkeletonColors;
        this.defaultFleshMask = createFleshMask();
    }

    public int sizeX() {
        return sizeX;
    }

    public int sizeY() {
        return sizeY;
    }

    public int sizeZ() {
        return sizeZ;
    }

    public int renderMinX() {
        return renderMinX;
    }

    public int renderMinY() {
        return renderMinY;
    }

    public int renderMinZ() {
        return renderMinZ;
    }

    public double hitMinX() {
        return hitMinX;
    }

    public double hitMinY() {
        return hitMinY;
    }

    public double hitMinZ() {
        return hitMinZ;
    }

    public double hitMaxX() {
        return hitMaxX;
    }

    public double hitMaxY() {
        return hitMaxY;
    }

    public double hitMaxZ() {
        return hitMaxZ;
    }

    public int shellColor() {
        return shellColor;
    }

    public int voxelCount() {
        return sizeX * sizeY * sizeZ;
    }

    public int index(int x, int y, int z) {
        return x + sizeX * (y + sizeY * z);
    }

    public boolean contains(double localX, double localY, double localZ) {
        return localX >= hitMinX && localX <= hitMaxX
                && localY >= hitMinY && localY <= hitMaxY
                && localZ >= hitMinZ && localZ <= hitMaxZ;
    }

    public double distanceToBoxSqr(double localX, double localY, double localZ) {
        double dx = distanceToAxis(localX, hitMinX, hitMaxX);
        double dy = distanceToAxis(localY, hitMinY, hitMaxY);
        double dz = distanceToAxis(localZ, hitMinZ, hitMaxZ);
        return dx * dx + dy * dy + dz * dz;
    }

    public double clampVoxelX(double localX) {
        return clampToVoxelRange((localX - hitMinX) / VOXEL_BLOCK_SIZE, sizeX);
    }

    public double clampVoxelY(double localY) {
        return clampToVoxelRange((hitMaxY - localY) / VOXEL_BLOCK_SIZE, sizeY);
    }

    public double clampVoxelZ(double localZ) {
        return clampToVoxelRange((localZ - hitMinZ) / VOXEL_BLOCK_SIZE, sizeZ);
    }

    public BitSet createFreshShellMask() {
        return (BitSet) defaultShellMask.clone();
    }

    public boolean isShellIntact(BitSet mask) {
        return defaultShellMask.equals(mask);
    }

    public BitSet skeletonMask() {
        return (BitSet) skeletonMask.clone();
    }

    public boolean hasSkeletonVoxel(int index) {
        return index >= 0 && index < voxelCount() && skeletonMask.get(index);
    }

    public BitSet createFreshFleshMask() {
        return (BitSet) defaultFleshMask.clone();
    }

    public boolean isFleshIntact(BitSet mask) {
        return defaultFleshMask.equals(mask);
    }

    public int skeletonColor(int index) {
        if (index < 0 || index >= skeletonColors.length) {
            return BONE_COLOR;
        }
        int color = skeletonColors[index];
        return color != 0 ? color : BONE_COLOR;
    }

    private BitSet createShellMask() {
        BitSet mask = new BitSet(voxelCount());
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    if (x == 0 || x == sizeX - 1
                            || y == 0 || y == sizeY - 1
                            || z == 0 || z == sizeZ - 1) {
                        mask.set(index(x, y, z));
                    }
                }
            }
        }
        return mask;
    }

    private BitSet createFleshMask() {
        BitSet mask = new BitSet(voxelCount());
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    int index = index(x, y, z);
                    if (!defaultShellMask.get(index) && !skeletonMask.get(index)) {
                        mask.set(index);
                    }
                }
            }
        }
        return mask;
    }

    private BitSet createSkeletonMask() {
        BitSet mask = new BitSet(voxelCount());
        if (this == HEAD) {
            setHollowBox(mask, 1, 0, 1, 6, 5, 6);
            setBox(mask, 2, 5, 1, 5, 5, 2);
            setBox(mask, 2, 6, 1, 5, 7, 5);
            clearBox(mask, 2, 2, 1, 3, 3, 1);
            clearBox(mask, 4, 2, 1, 5, 3, 1);
            clearBox(mask, 3, 4, 1, 4, 4, 1);
            return mask;
        }

        if (this == BODY) {
            setBox(mask, 3, 1, 2, 4, 10, 2);
            setBox(mask, 3, 3, 1, 4, 8, 1);
            setBox(mask, 2, 1, 1, 5, 2, 2);
            setBox(mask, 2, 9, 1, 5, 10, 2);
            for (int y = 3; y <= 8; y++) {
                setBox(mask, 1, y, 1, 6, y, 1);
                setBox(mask, 1, y, 2, 1, y, 2);
                setBox(mask, 6, y, 2, 6, y, 2);
            }
            return mask;
        }

        if (this == RIGHT_ARM || this == LEFT_ARM) {
            setBox(mask, 1, 1, 1, 2, 4, 2);
            setBox(mask, 1, 6, 1, 1, 10, 2);
            setBox(mask, 2, 6, 1, 2, 10, 2);
            return mask;
        }

        setBox(mask, 1, 1, 1, 2, 5, 2);
        setBox(mask, 1, 6, 1, 1, 10, 2);
        setBox(mask, 2, 6, 1, 2, 10, 2);
        return mask;
    }

    private void setHollowBox(BitSet mask, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ) {
                        mask.set(index(x, y, z));
                    }
                }
            }
        }
    }

    private void setBox(BitSet mask, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    mask.set(index(x, y, z));
                }
            }
        }
    }

    private void clearBox(BitSet mask, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    mask.clear(index(x, y, z));
                }
            }
        }
    }

    private static double distanceToAxis(double value, double min, double max) {
        if (value < min) {
            return min - value;
        }
        if (value > max) {
            return value - max;
        }
        return 0.0D;
    }

    private static double clampToVoxelRange(double value, int size) {
        return Math.max(0.0D, Math.min(value, Math.nextDown(size)));
    }

    private int[] createSkeletonColors(BitSet mask, int color) {
        int[] colors = new int[voxelCount()];
        return fillSkeletonColors(mask, color, colors);
    }

    private static int[] fillSkeletonColors(BitSet mask, int color, int[] colors) {
        for (int index = mask.nextSetBit(0); index >= 0; index = mask.nextSetBit(index + 1)) {
            if (index >= 0 && index < colors.length) {
                colors[index] = color;
            }
        }
        return colors;
    }

    private int[] normalizeSkeletonColors(int[] sourceColors, BitSet mask, int defaultColor) {
        int[] normalized = new int[voxelCount()];
        if (sourceColors != null) {
            System.arraycopy(sourceColors, 0, normalized, 0, Math.min(sourceColors.length, normalized.length));
        }
        for (int index = mask.nextSetBit(0); index >= 0; index = mask.nextSetBit(index + 1)) {
            if (normalized[index] == 0) {
                normalized[index] = defaultColor;
            }
        }
        return normalized;
    }
}
