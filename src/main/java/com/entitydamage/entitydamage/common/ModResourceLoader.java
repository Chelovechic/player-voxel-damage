package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

final class ModResourceLoader {
    private ModResourceLoader() {
    }

    static InputStream open(String resourcePath) throws IOException {
        EntityDamageMod.LOGGER.debug("Resolving mod resource path: {}", resourcePath);
        IModFileInfo modFileInfo = ModList.get() != null ? ModList.get().getModFileById(EntityDamageMod.MODID) : null;
        if (modFileInfo == null) {
            EntityDamageMod.LOGGER.debug(
                    "ModList did not return mod file for id {} while resolving {}. Falling back to classpath lookup.",
                    EntityDamageMod.MODID,
                    resourcePath);
        }
        if (modFileInfo != null) {
            Path modPath = modFileInfo.getFile().findResource(split(resourcePath));
            EntityDamageMod.LOGGER.debug(
                    "Resolved mod file candidate path for {}: {} (exists={}, directory={})",
                    resourcePath,
                    modPath,
                    Files.exists(modPath),
                    Files.isDirectory(modPath));
            if (Files.exists(modPath) && !Files.isDirectory(modPath)) {
                EntityDamageMod.LOGGER.debug("Opening resource {} from mod file path {}.", resourcePath, modPath);
                return Files.newInputStream(modPath);
            }
        }

        InputStream classpathStream = ModResourceLoader.class.getClassLoader().getResourceAsStream(resourcePath);
        if (classpathStream != null) {
            EntityDamageMod.LOGGER.debug("Opening resource {} from classpath.", resourcePath);
        } else {
            EntityDamageMod.LOGGER.warn(
                    "Resource {} was not found in mod file path or classpath.",
                    resourcePath);
        }
        return classpathStream;
    }

    private static String[] split(String resourcePath) {
        return resourcePath.replace('\\', '/').split("/");
    }
}
