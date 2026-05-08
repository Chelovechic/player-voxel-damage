package com.entitydamage.entitydamage.common;

import java.util.BitSet;

public record VoxelSkeletonData(BitSet mask, int[] colors) {
    public VoxelSkeletonData {
        mask = (BitSet) mask.clone();
        colors = colors == null ? null : colors.clone();
    }

    public BitSet maskCopy() {
        return (BitSet) mask.clone();
    }

    public BitSet maskView() {
        return mask;
    }

    public int[] colorsCopy() {
        return colors == null ? null : colors.clone();
    }

    public int colorAt(int index, int fallbackColor) {
        if (colors == null || index < 0 || index >= colors.length) {
            return fallbackColor;
        }
        int color = colors[index];
        return color != 0 ? color : fallbackColor;
    }
}
