package com.entitydamage.entitydamage.mixin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class EntityDamageMixinPlugin implements IMixinConfigPlugin {
    private static final String TACZ_ENTITY_UTIL = "com.tacz.guns.util.EntityUtil";
    private static final String POINTBLANK_HITSCAN = "com.vicmatskiv.pointblank.util.HitScan";
    private static final Logger LOGGER = LogManager.getLogger("EntityDamage/Mixin");
    private static boolean loggedTaczMixinState;
    private static boolean loggedPointBlankMixinState;

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("tacz.EntityUtilMixin")) {
            boolean present = isClassResourcePresent(TACZ_ENTITY_UTIL);
            if (!loggedTaczMixinState) {
                LOGGER.info("TACZ EntityUtil mixin {}.", present ? "enabled" : "disabled");
                loggedTaczMixinState = true;
            }
            return present;
        }
        if (mixinClassName.endsWith("pointblank.HitScanMixin")) {
            boolean present = isClassResourcePresent(POINTBLANK_HITSCAN);
            if (!loggedPointBlankMixinState) {
                LOGGER.info("Point Blank HitScan mixin {}.", present ? "enabled" : "disabled");
                loggedPointBlankMixinState = true;
            }
            return present;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    private static boolean isClassResourcePresent(String className) {
        String resourcePath = className.replace('.', '/') + ".class";
        return EntityDamageMixinPlugin.class.getClassLoader().getResource(resourcePath) != null;
    }
}
