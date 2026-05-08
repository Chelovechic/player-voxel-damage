package com.entitydamage.entitydamage.client;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.entitydamage.entitydamage.common.BbModelVoxelLoader;
import com.entitydamage.entitydamage.common.VoxelBodyPart;
import com.entitydamage.entitydamage.common.VoxelSkeletonData;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Optional;

public final class ClientVoxelModelManager {
    private static final EnumMap<VoxelBodyPart, VoxelSkeletonData> CACHE = new EnumMap<>(VoxelBodyPart.class);
    private static ResourceManager lastResourceManager;

    private ClientVoxelModelManager() {
    }

    public static VoxelSkeletonData modelFor(VoxelBodyPart part) {
        ensureLoaded();
        return CACHE.getOrDefault(part, fallback(part));
    }

    private static void ensureLoaded() {
        Minecraft minecraft = Minecraft.getInstance();
        ResourceManager resourceManager = minecraft.getResourceManager();
        if (resourceManager == lastResourceManager && !CACHE.isEmpty()) {
            return;
        }

        CACHE.clear();
        lastResourceManager = resourceManager;
        EntityDamageMod.LOGGER.info("Reloading client voxel models from ResourceManager instance {}.", resourceManager.getClass().getName());
        for (VoxelBodyPart part : VoxelBodyPart.values()) {
            VoxelSkeletonData loaded = loadPart(resourceManager, part);
            if (loaded != null) {
                EntityDamageMod.LOGGER.info(
                        "Client voxel model loaded for {} with {} voxels.",
                        part.name().toLowerCase(),
                        loaded.mask().cardinality());
                CACHE.put(part, loaded);
            } else {
                VoxelSkeletonData fallback = fallback(part);
                EntityDamageMod.LOGGER.warn(
                        "Client voxel model fallback used for {} ({} voxels).",
                        part.name().toLowerCase(),
                        fallback.mask().cardinality());
                CACHE.put(part, fallback);
            }
        }
    }

    private static VoxelSkeletonData loadPart(ResourceManager resourceManager, VoxelBodyPart part) {
        for (String candidate : BbModelVoxelLoader.candidates(part)) {
            ResourceLocation location = new ResourceLocation(EntityDamageMod.MODID + ":player_models/" + candidate);
            EntityDamageMod.LOGGER.debug("Client lookup for part {} candidate {} at {}.",
                    part.name().toLowerCase(), candidate, location);
            Optional<Resource> resource = resourceManager.getResource(location);
            if (resource.isEmpty()) {
                EntityDamageMod.LOGGER.debug("Client resource not found for {} ({}, part {}).",
                        candidate, location, part.name().toLowerCase());
                continue;
            }
            EntityDamageMod.LOGGER.debug("Client resource found for {} ({}, part {}).",
                    candidate, location, part.name().toLowerCase());

            try (Reader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                VoxelSkeletonData data = BbModelVoxelLoader.parseModel(part, root, candidate);
                if (data != null && !data.mask().isEmpty()) {
                    EntityDamageMod.LOGGER.debug(
                            "Client parse succeeded for {} (part {}) with {} voxels.",
                            candidate,
                            part.name().toLowerCase(),
                            data.mask().cardinality());
                    return data;
                }
                EntityDamageMod.LOGGER.warn(
                        "Client parse for {} (part {}) returned {}.",
                        candidate,
                        part.name().toLowerCase(),
                        data == null ? "null data" : "an empty mask");
            } catch (Exception exception) {
                EntityDamageMod.LOGGER.error(
                        "Failed to load client player model {} for {}. Resource location: {}. Exception: {}: {}",
                        candidate,
                        part.name().toLowerCase(),
                        location,
                        exception.getClass().getName(),
                        exception.getMessage(),
                        exception);
            }
        }
        EntityDamageMod.LOGGER.warn(
                "No client model candidate loaded for {}. ResourceManager fallback will be used.",
                part.name().toLowerCase());
        return null;
    }

    private static VoxelSkeletonData fallback(VoxelBodyPart part) {
        var mask = part.skeletonMask();
        int[] colors = new int[part.voxelCount()];
        for (int index = mask.nextSetBit(0); index >= 0; index = mask.nextSetBit(index + 1)) {
            colors[index] = part.skeletonColor(index);
        }
        return new VoxelSkeletonData(mask, colors);
    }
}
