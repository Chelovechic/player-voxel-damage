package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

final class BbModelTextureLoader {
    private BbModelTextureLoader() {
    }

    static Map<String, BufferedImage> loadTextures(JsonObject root, String resourceRoot, String modelFileName) {
        Map<String, BufferedImage> textures = new HashMap<>();
        JsonArray definitions = root.has("textures") && root.get("textures").isJsonArray()
                ? root.getAsJsonArray("textures")
                : null;
        if (definitions == null) {
            return textures;
        }

        for (JsonElement definitionElement : definitions) {
            if (!definitionElement.isJsonObject()) {
                continue;
            }
            JsonObject definition = definitionElement.getAsJsonObject();
            String id = definition.has("id") ? normalizeTextureKey(definition.get("id").getAsString()) : null;
            if (id == null || id.isBlank()) {
                continue;
            }
            BufferedImage image = loadTexture(definition, resourceRoot);
            if (image != null) {
                textures.put(id, image);
            } else {
                EntityDamageMod.LOGGER.warn("Blockbench model {} has texture {} but it could not be loaded.", modelFileName, id);
            }
        }
        return textures;
    }

    static int resolveCubeColor(JsonObject cube, Map<String, BufferedImage> textures) {
        if (!cube.has("faces") || !cube.get("faces").isJsonObject() || textures.isEmpty()) {
            return VoxelBodyPart.BONE_COLOR;
        }

        long red = 0L;
        long green = 0L;
        long blue = 0L;
        long samples = 0L;
        JsonObject faces = cube.getAsJsonObject("faces");
        for (Map.Entry<String, JsonElement> entry : faces.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject face = entry.getValue().getAsJsonObject();
            BufferedImage texture = textureForFace(face, textures);
            if (texture == null) {
                continue;
            }

            int color = averageFaceColor(face, texture);
            if (((color >>> 24) & 0xFF) < 16) {
                continue;
            }
            red += (color >> 16) & 0xFF;
            green += (color >> 8) & 0xFF;
            blue += color & 0xFF;
            samples++;
        }

        if (samples == 0L) {
            return VoxelBodyPart.BONE_COLOR;
        }
        int avgRed = (int) Math.max(0L, Math.min(255L, red / samples));
        int avgGreen = (int) Math.max(0L, Math.min(255L, green / samples));
        int avgBlue = (int) Math.max(0L, Math.min(255L, blue / samples));
        return (avgRed << 16) | (avgGreen << 8) | avgBlue;
    }

    private static BufferedImage loadTexture(JsonObject definition, String resourceRoot) {
        String source = definition.has("source") ? definition.get("source").getAsString() : "";
        if (source.startsWith("data:image/")) {
            int separator = source.indexOf(',');
            if (separator >= 0 && separator + 1 < source.length()) {
                try {
                    byte[] imageBytes = Base64.getDecoder().decode(source.substring(separator + 1).getBytes(StandardCharsets.UTF_8));
                    return ImageIO.read(new ByteArrayInputStream(imageBytes));
                } catch (Exception exception) {
                    EntityDamageMod.LOGGER.error("Failed to decode embedded Blockbench texture.", exception);
                }
            }
        }

        String path = definition.has("path") ? definition.get("path").getAsString() : "";
        String fileName = extractFileName(path);
        if (fileName.isBlank()) {
            return null;
        }

        try (InputStream stream = ModResourceLoader.open(resourceRoot + fileName)) {
            return stream == null ? null : ImageIO.read(stream);
        } catch (Exception exception) {
            EntityDamageMod.LOGGER.error("Failed to read external Blockbench texture {}.", fileName, exception);
            return null;
        }
    }

    private static BufferedImage textureForFace(JsonObject face, Map<String, BufferedImage> textures) {
        if (!face.has("texture")) {
            return null;
        }
        String key = normalizeTextureKey(face.get("texture").getAsString());
        return textures.get(key);
    }

    private static int averageFaceColor(JsonObject face, BufferedImage texture) {
        JsonArray uv = face.has("uv") && face.get("uv").isJsonArray() ? face.getAsJsonArray("uv") : null;
        if (uv == null || uv.size() < 4) {
            return 0;
        }

        double minU = Math.min(uv.get(0).getAsDouble(), uv.get(2).getAsDouble());
        double maxU = Math.max(uv.get(0).getAsDouble(), uv.get(2).getAsDouble());
        double minV = Math.min(uv.get(1).getAsDouble(), uv.get(3).getAsDouble());
        double maxV = Math.max(uv.get(1).getAsDouble(), uv.get(3).getAsDouble());

        int startX = clamp((int) Math.floor(minU), 0, texture.getWidth() - 1);
        int endX = clamp((int) Math.ceil(maxU) - 1, 0, texture.getWidth() - 1);
        int startY = clamp((int) Math.floor(minV), 0, texture.getHeight() - 1);
        int endY = clamp((int) Math.ceil(maxV) - 1, 0, texture.getHeight() - 1);

        long alpha = 0L;
        long red = 0L;
        long green = 0L;
        long blue = 0L;
        long count = 0L;
        for (int y = startY; y <= endY; y++) {
            for (int x = startX; x <= endX; x++) {
                int argb = texture.getRGB(x, y);
                int pixelAlpha = (argb >>> 24) & 0xFF;
                if (pixelAlpha < 16) {
                    continue;
                }
                alpha += pixelAlpha;
                red += (argb >> 16) & 0xFF;
                green += (argb >> 8) & 0xFF;
                blue += argb & 0xFF;
                count++;
            }
        }

        if (count == 0L) {
            return 0;
        }
        int avgAlpha = (int) Math.max(0L, Math.min(255L, alpha / count));
        int avgRed = (int) Math.max(0L, Math.min(255L, red / count));
        int avgGreen = (int) Math.max(0L, Math.min(255L, green / count));
        int avgBlue = (int) Math.max(0L, Math.min(255L, blue / count));
        return (avgAlpha << 24) | (avgRed << 16) | (avgGreen << 8) | avgBlue;
    }

    private static String normalizeTextureKey(String key) {
        if (key == null) {
            return "";
        }
        return key.startsWith("#") ? key.substring(1) : key;
    }

    private static String extractFileName(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
