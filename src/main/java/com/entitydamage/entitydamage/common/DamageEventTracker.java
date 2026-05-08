package com.entitydamage.entitydamage.common;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DamageEventTracker {
    private static final long BURST_WINDOW_TICKS = 6L;
    private static final Map<UUID, RecentDamage> LAST_DAMAGE = new HashMap<>();
    private static final Map<UUID, EnumMap<VoxelBodyPart, ArrayDeque<PartImpact>>> PART_IMPACTS = new HashMap<>();

    private DamageEventTracker() {
    }

    public static void recordDamage(LivingEntity target, DamageSource source, float amount, float healthBefore, @Nullable VoxelHitResolver.ResolvedHit hit) {
        recordDamage(target.getUUID(), target.level().getGameTime(), source, amount, healthBefore, hit, false);
    }

    public static void recordDamage(UUID targetId, long gameTime, DamageSource source, float amount, float healthBefore, @Nullable VoxelHitResolver.ResolvedHit hit) {
        recordDamage(targetId, gameTime, source, amount, healthBefore, hit, false);
    }

    public static void recordDamage(LivingEntity target, DamageSource source, float amount, float healthBefore, @Nullable VoxelHitResolver.ResolvedHit hit, boolean directExplosiveProjectile) {
        recordDamage(target.getUUID(), target.level().getGameTime(), source, amount, healthBefore, hit, directExplosiveProjectile);
    }

    public static void recordDamage(UUID targetId, long gameTime, DamageSource source, float amount, float healthBefore, @Nullable VoxelHitResolver.ResolvedHit hit, boolean directExplosiveProjectile) {
        Entity direct = source.getDirectEntity();
        Entity causing = source.getEntity();
        Vec3 sourcePos = hit != null ? hit.worldHitPos() : source.getSourcePosition();
        ResourceLocation directType = direct != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType()) : null;
        boolean explosive = source.is(DamageTypeTags.IS_EXPLOSION);
        LAST_DAMAGE.put(targetId, new RecentDamage(
                amount,
                healthBefore,
                gameTime,
                explosive,
                directExplosiveProjectile,
                sourcePos,
                direct != null ? direct.getUUID() : null,
                causing != null ? causing.getUUID() : null,
                directType,
                hit != null ? hit.part() : null
        ));
        if (hit != null) {
            recordPartHit(targetId, hit.part(), hit.worldHitPos(), gameTime);
        }
    }

    public static int recordPartHit(UUID targetId, VoxelBodyPart part, Vec3 hitPos, long gameTime) {
        EnumMap<VoxelBodyPart, ArrayDeque<PartImpact>> byPart = PART_IMPACTS.computeIfAbsent(targetId, ignored -> new EnumMap<>(VoxelBodyPart.class));
        ArrayDeque<PartImpact> impacts = byPart.computeIfAbsent(part, ignored -> new ArrayDeque<>());
        pruneImpacts(impacts, gameTime);
        impacts.addLast(new PartImpact(gameTime, hitPos));
        pruneImpacts(impacts, gameTime);
        return impacts.size();
    }

    public static int recentPartHits(UUID targetId, VoxelBodyPart part, long gameTime) {
        EnumMap<VoxelBodyPart, ArrayDeque<PartImpact>> byPart = PART_IMPACTS.get(targetId);
        if (byPart == null) {
            return 0;
        }
        ArrayDeque<PartImpact> impacts = byPart.get(part);
        if (impacts == null) {
            return 0;
        }
        pruneImpacts(impacts, gameTime);
        return impacts.size();
    }

    @Nullable
    public static Vec3 latestPartImpact(UUID targetId, VoxelBodyPart part, long gameTime) {
        EnumMap<VoxelBodyPart, ArrayDeque<PartImpact>> byPart = PART_IMPACTS.get(targetId);
        if (byPart == null) {
            return null;
        }
        ArrayDeque<PartImpact> impacts = byPart.get(part);
        if (impacts == null) {
            return null;
        }
        pruneImpacts(impacts, gameTime);
        PartImpact latest = impacts.peekLast();
        return latest != null ? latest.position() : null;
    }

    public static List<VoxelBodyPart> partsByClosestRecentImpact(UUID targetId, Vec3 position, long gameTime) {
        EnumMap<VoxelBodyPart, ArrayDeque<PartImpact>> byPart = PART_IMPACTS.get(targetId);
        if (byPart == null) {
            return List.of();
        }
        return byPart.entrySet().stream()
                .peek(entry -> pruneImpacts(entry.getValue(), gameTime))
                .filter(entry -> !entry.getValue().isEmpty())
                .sorted(Comparator.comparingDouble(entry -> entry.getValue().getLast().position().distanceToSqr(position)))
                .map(Map.Entry::getKey)
                .toList();
    }

    @Nullable
    public static RecentDamage lastDamage(UUID entityId) {
        return LAST_DAMAGE.get(entityId);
    }

    public static void clear(UUID entityId) {
        LAST_DAMAGE.remove(entityId);
        PART_IMPACTS.remove(entityId);
    }

    public static void clearPartHistory(UUID entityId, VoxelBodyPart part) {
        EnumMap<VoxelBodyPart, ArrayDeque<PartImpact>> byPart = PART_IMPACTS.get(entityId);
        if (byPart == null) {
            return;
        }
        byPart.remove(part);
        if (byPart.isEmpty()) {
            PART_IMPACTS.remove(entityId);
        }
    }

    private static void pruneImpacts(ArrayDeque<PartImpact> impacts, long gameTime) {
        while (!impacts.isEmpty() && gameTime - impacts.peekFirst().gameTime() > BURST_WINDOW_TICKS) {
            impacts.removeFirst();
        }
    }

    public record RecentDamage(
            float amount,
            float healthBefore,
            long gameTime,
            boolean explosive,
            boolean directExplosiveProjectile,
            @Nullable Vec3 sourcePos,
            @Nullable UUID directEntityId,
            @Nullable UUID causingEntityId,
            @Nullable ResourceLocation directEntityType,
            @Nullable VoxelBodyPart impactedPart
    ) {
        public boolean isDirectExplosiveProjectile() {
            if (directExplosiveProjectile) {
                return true;
            }
            if (directEntityType == null) {
                return false;
            }
            String path = directEntityType.getPath().toLowerCase();
            return path.contains("rocket") || path.contains("grenade") || path.contains("rpg") || path.contains("m320");
        }
    }

    private record PartImpact(long gameTime, Vec3 position) {
    }
}
