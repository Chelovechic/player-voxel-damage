package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

public final class BbModelVoxelLoader {
    private static final String MODEL_ROOT = "assets/" + EntityDamageMod.MODID + "/player_models/";

    private BbModelVoxelLoader() {
    }

    static VoxelSkeletonData loadSkeleton(VoxelBodyPart part) {
        EntityDamageMod.LOGGER.info("Starting Blockbench skeleton load for part {}. Candidates: {}",
                part.name().toLowerCase(),
                String.join(", ", resourceCandidates(part)));
        for (String candidate : resourceCandidates(part)) {
            EntityDamageMod.LOGGER.debug("Trying Blockbench candidate {} for part {}.", candidate, part.name().toLowerCase());
            VoxelSkeletonData loaded = tryLoad(part, candidate);
            if (loaded != null && !loaded.mask().isEmpty()) {
                EntityDamageMod.LOGGER.info(
                        "Loaded player model {} for {}. Voxels in mask: {}.",
                        candidate,
                        part.name().toLowerCase(),
                        loaded.mask().cardinality());
                return loaded;
            }
            if (loaded != null) {
                EntityDamageMod.LOGGER.warn(
                        "Candidate {} for {} returned an empty mask; trying next fallback candidate.",
                        candidate,
                        part.name().toLowerCase());
            } else {
                EntityDamageMod.LOGGER.debug(
                        "Candidate {} for {} did not produce skeleton data.",
                        candidate,
                        part.name().toLowerCase());
            }
        }
        EntityDamageMod.LOGGER.warn(
                "No Blockbench skeleton model could be loaded for {}. Built-in fallback skeleton will be used.",
                part.name().toLowerCase());
        return null;
    }

    private static VoxelSkeletonData tryLoad(VoxelBodyPart part, String fileName) {
        String resourcePath = MODEL_ROOT + fileName;
        EntityDamageMod.LOGGER.debug(
                "Opening Blockbench resource for {}: {}",
                part.name().toLowerCase(),
                resourcePath);
        try (InputStream stream = ModResourceLoader.open(resourcePath)) {
            if (stream == null) {
                EntityDamageMod.LOGGER.warn(
                        "Resource stream is null for {} (part {}). Resource was not found in mod file or classpath.",
                        resourcePath,
                        part.name().toLowerCase());
                return null;
            }
            EntityDamageMod.LOGGER.debug(
                    "Resource stream opened successfully for {} (part {}).",
                    resourcePath,
                    part.name().toLowerCase());
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                EntityDamageMod.LOGGER.debug(
                        "Parsed JSON for {} (part {}). Top-level keys: {}",
                        resourcePath,
                        part.name().toLowerCase(),
                        root.keySet());
                return parseModel(part, root, fileName, resourcePath);
            }
        } catch (Exception exception) {
            EntityDamageMod.LOGGER.error(
                    "Failed to load Blockbench model {} for {}. Exception: {}: {}",
                    resourcePath,
                    part.name().toLowerCase(),
                    exception.getClass().getName(),
                    exception.getMessage(),
                    exception);
            return null;
        }
    }

    private static void markCube(
            BitSet mask,
            int[] colors,
            VoxelBodyPart part,
            int color,
            double fromX,
            double fromY,
            double fromZ,
            double toX,
            double toY,
            double toZ
    ) {
        double minX = Math.min(fromX, toX);
        double minY = Math.min(fromY, toY);
        double minZ = Math.min(fromZ, toZ);
        double maxX = Math.max(fromX, toX);
        double maxY = Math.max(fromY, toY);
        double maxZ = Math.max(fromZ, toZ);

        for (int x = 0; x < part.sizeX(); x++) {
            double voxelMinX = part.renderMinX() + x;
            double voxelMaxX = voxelMinX + 1.0D;
            if (!overlaps(voxelMinX, voxelMaxX, minX, maxX)) {
                continue;
            }
            for (int y = 0; y < part.sizeY(); y++) {
                double voxelMinY = part.renderMinY() + y;
                double voxelMaxY = voxelMinY + 1.0D;
                if (!overlaps(voxelMinY, voxelMaxY, minY, maxY)) {
                    continue;
                }
                for (int z = 0; z < part.sizeZ(); z++) {
                    double voxelMinZ = part.renderMinZ() + z;
                    double voxelMaxZ = voxelMinZ + 1.0D;
                    if (overlaps(voxelMinZ, voxelMaxZ, minZ, maxZ)) {
                        int index = part.index(x, y, z);
                        mask.set(index);
                        colors[index] = color;
                    }
                }
            }
        }
    }

    private static boolean overlaps(double aMin, double aMax, double bMin, double bMax) {
        return aMin < bMax && bMin < aMax;
    }

    public static String[] candidates(VoxelBodyPart part) {
        return resourceCandidates(part).clone();
    }

    public static VoxelSkeletonData parseModel(VoxelBodyPart part, JsonObject root, String fileName) {
        return parseModel(part, root, fileName, MODEL_ROOT + fileName);
    }

    private static VoxelSkeletonData parseModel(VoxelBodyPart part, JsonObject root, String fileName, String resourcePath) {
        Map<String, java.awt.image.BufferedImage> textures = BbModelTextureLoader.loadTextures(root, MODEL_ROOT, fileName);
        JsonArray elements = root.has("elements") && root.get("elements").isJsonArray()
                ? root.getAsJsonArray("elements")
                : null;
        if (elements == null || elements.isEmpty()) {
            EntityDamageMod.LOGGER.warn(
                    "Blockbench model {} has no usable elements. Has 'elements' key: {}, element count: {}",
                    resourcePath,
                    root.has("elements"),
                    elements == null ? 0 : elements.size());
            return null;
        }
        EntityDamageMod.LOGGER.debug(
                "Blockbench model {} has {} elements and {} resolved textures.",
                resourcePath,
                elements.size(),
                textures.size());

        List<CubeDefinition> cubes = new ArrayList<>();
        BitSet mask = new BitSet(part.voxelCount());
        int[] colors = new int[part.voxelCount()];
        for (JsonElement element : elements) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject cube = element.getAsJsonObject();
            if (cube.has("type") && !"cube".equals(cube.get("type").getAsString())) {
                continue;
            }
            if (cube.has("export") && !cube.get("export").getAsBoolean()) {
                continue;
            }
            JsonArray from = cube.has("from") && cube.get("from").isJsonArray() ? cube.getAsJsonArray("from") : null;
            JsonArray to = cube.has("to") && cube.get("to").isJsonArray() ? cube.getAsJsonArray("to") : null;
            if (from == null || to == null || from.size() < 3 || to.size() < 3) {
                continue;
            }

            int color = BbModelTextureLoader.resolveCubeColor(cube, textures);
            cubes.add(CubeDefinition.fromBounds(
                    from.get(0).getAsDouble(), from.get(1).getAsDouble(), from.get(2).getAsDouble(),
                    to.get(0).getAsDouble(), to.get(1).getAsDouble(), to.get(2).getAsDouble(),
                    color));
        }

        if (cubes.isEmpty()) {
            EntityDamageMod.LOGGER.warn(
                    "Blockbench model {} produced zero usable cubes after filtering. " +
                            "Possible reasons: unsupported element types, missing from/to, or export=false.",
                    resourcePath);
            return null;
        }

        ModelTransform transform = ModelTransform.centeredToPart(part, cubes);
        EntityDamageMod.LOGGER.debug(
                "Applying transform for {} from {} cubes. sourceCenter=({}, {}, {}), targetCenter=({}, {}, {}), scale=({}, {}, {}).",
                resourcePath,
                cubes.size(),
                transform.sourceCenterX,
                transform.sourceCenterY,
                transform.sourceCenterZ,
                transform.targetCenterX,
                transform.targetCenterY,
                transform.targetCenterZ,
                transform.scaleX,
                transform.scaleY,
                transform.scaleZ);
        for (CubeDefinition cube : cubes) {
            markCube(mask, colors, part, cube.color(),
                    transform.transformX(cube.minX()), transform.transformY(cube.minY()), transform.transformZ(cube.minZ()),
                    transform.transformX(cube.maxX()), transform.transformY(cube.maxY()), transform.transformZ(cube.maxZ()));
        }
        EntityDamageMod.LOGGER.debug(
                "Voxelization result for {} (part {}): {} occupied voxels out of {}.",
                resourcePath,
                part.name().toLowerCase(),
                mask.cardinality(),
                part.voxelCount());
        return mask.isEmpty() ? null : new VoxelSkeletonData(mask, colors);
    }

    private static String[] resourceCandidates(VoxelBodyPart part) {
        // Important: this method is called from VoxelBodyPart enum constructors.
        // Avoid direct comparisons to VoxelBodyPart.X constants here, because enum
        // static fields may not be fully assigned yet during class initialization.
        return switch (part.name()) {
            case "HEAD" -> new String[]{"head.bbmodel"};
            case "BODY" -> new String[]{"body.bbmodel"};
            case "RIGHT_ARM" -> new String[]{"right_arm.bbmodel", "arm_right.bbmodel", "arm.bbmodel"};
            case "LEFT_ARM" -> new String[]{"left_arm.bbmodel", "arm_left.bbmodel", "arm.bbmodel"};
            case "RIGHT_LEG" -> new String[]{"right_leg.bbmodel", "leg_right.bbmodel", "leg.bbmodel"};
            case "LEFT_LEG" -> new String[]{"left_leg.bbmodel", "leg_left.bbmodel", "leg.bbmodel"};
            default -> new String[]{"left_leg.bbmodel", "leg_left.bbmodel", "leg.bbmodel"};
        };
    }

    private record CubeDefinition(
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ,
            int color
    ) {
        static CubeDefinition fromBounds(
                double fromX,
                double fromY,
                double fromZ,
                double toX,
                double toY,
                double toZ,
                int color
        ) {
            return new CubeDefinition(Math.min(fromX, toX),
                    Math.min(fromY, toY),
                    Math.min(fromZ, toZ),
                    Math.max(fromX, toX),
                    Math.max(fromY, toY),
                    Math.max(fromZ, toZ),
                    color);
        }
    }

    private record ModelTransform(
            double sourceCenterX,
            double sourceCenterY,
            double sourceCenterZ,
            double targetCenterX,
            double targetCenterY,
            double targetCenterZ,
            double scaleX,
            double scaleY,
            double scaleZ
    ) {
        static ModelTransform centeredToPart(VoxelBodyPart part, List<CubeDefinition> cubes) {
            double minX = Double.POSITIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            double maxZ = Double.NEGATIVE_INFINITY;

            for (CubeDefinition cube : cubes) {
                minX = Math.min(minX, cube.minX());
                minY = Math.min(minY, cube.minY());
                minZ = Math.min(minZ, cube.minZ());
                maxX = Math.max(maxX, cube.maxX());
                maxY = Math.max(maxY, cube.maxY());
                maxZ = Math.max(maxZ, cube.maxZ());
            }

            double sourceSizeX = Math.max(1.0D, maxX - minX);
            double sourceSizeY = Math.max(1.0D, maxY - minY);
            double sourceSizeZ = Math.max(1.0D, maxZ - minZ);
            double scaleX = sourceSizeX > part.sizeX() ? part.sizeX() / sourceSizeX : 1.0D;
            double scaleY = sourceSizeY > part.sizeY() ? part.sizeY() / sourceSizeY : 1.0D;
            double scaleZ = sourceSizeZ > part.sizeZ() ? part.sizeZ() / sourceSizeZ : 1.0D;
            return new ModelTransform(
                    (minX + maxX) * 0.5D,
                    (minY + maxY) * 0.5D,
                    (minZ + maxZ) * 0.5D,
                    part.renderMinX() + part.sizeX() * 0.5D,
                    part.renderMinY() + part.sizeY() * 0.5D,
                    part.renderMinZ() + part.sizeZ() * 0.5D,
                    scaleX,
                    scaleY,
                    scaleZ
            );
        }

        double transformX(double value) {
            return (value - sourceCenterX) * scaleX + targetCenterX;
        }

        double transformY(double value) {
            return (value - sourceCenterY) * scaleY + targetCenterY;
        }

        double transformZ(double value) {
            return (value - sourceCenterZ) * scaleZ + targetCenterZ;
        }
    }
}
