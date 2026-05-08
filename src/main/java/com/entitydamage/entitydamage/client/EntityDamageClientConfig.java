package com.entitydamage.entitydamage.client;

import com.entitydamage.entitydamage.EntityDamageMod;
import net.minecraftforge.common.ForgeConfigSpec;

public final class EntityDamageClientConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue USE_MAX_RENDER_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue MAX_RENDER_DISTANCE_BLOCKS;
    public static final ForgeConfigSpec SPEC;

    static {
        BUILDER.push("render");

        USE_MAX_RENDER_DISTANCE = BUILDER
                .comment("If true, corpse/limb render distance is limited by maxRenderDistanceBlocks.")
                .define("useMaxRenderDistance", true);

        MAX_RENDER_DISTANCE_BLOCKS = BUILDER
                .comment("Maximum render distance for corpse/limb models in blocks.")
                .defineInRange("maxRenderDistanceBlocks", 28.0D, 1.0D, 512.0D);

        BUILDER.pop();
        SPEC = BUILDER.build();
    }

    private EntityDamageClientConfig() {
    }

    public static boolean useMaxRenderDistance() {
        return USE_MAX_RENDER_DISTANCE.get();
    }

    public static double maxRenderDistanceSqr() {
        double distance = MAX_RENDER_DISTANCE_BLOCKS.get();
        if (distance <= 0.0D) {
            EntityDamageMod.LOGGER.warn("Invalid maxRenderDistanceBlocks={} in client config; using 28.0.", distance);
            distance = 28.0D;
        }
        return distance * distance;
    }
}
