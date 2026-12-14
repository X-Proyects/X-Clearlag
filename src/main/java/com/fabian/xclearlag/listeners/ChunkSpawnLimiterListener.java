package com.fabian.xclearlag.listeners;

import com.fabian.xclearlag.managers.ConfigManager;
import com.fabian.xclearlag.managers.XConfig;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;

import java.util.Locale;

/**
 * Optional soft per-chunk entity spawn limiter to prevent farm/spawner lag spikes
 * between scheduled cleanup runs. Compatible with Bukkit, Paper, and Folia.
 */
public class ChunkSpawnLimiterListener implements Listener {

    private final ConfigManager configManager;

    public ChunkSpawnLimiterListener(ConfigManager configManager) {
        this.configManager = configManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        XConfig config = configManager.get();
        if (config == null || !config.spawnLimiter.enabled) {
            return;
        }

        XConfig.SpawnLimiterSettings limiter = config.spawnLimiter;
        if (limiter.maxMobsPerChunk <= 0 && limiter.maxSameTypePerChunk <= 0) {
            return;
        }

        CreatureSpawnEvent.SpawnReason reason = event.getSpawnReason();
        if (reason != null && limiter.ignoredReasons.contains(reason.name().toUpperCase(Locale.ROOT))) {
            return;
        }

        EntityType type = event.getEntityType();
        if (type == null || type == EntityType.PLAYER) {
            return;
        }

        String typeName = type.name().toUpperCase(Locale.ROOT);
        if (limiter.protectedEntities.contains(typeName)) {
            return;
        }
        if (!limiter.limitedEntities.isEmpty() && !limiter.limitedEntities.contains(typeName)) {
            return;
        }

        Location loc = event.getLocation();
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        if (config.isWorldDisabled(loc.getWorld().getName())) {
            return;
        }

        Chunk chunk = loc.getChunk();
        int sameTypeCount = 0;
        int totalLivingCount = 0;

        for (Entity entity : chunk.getEntities()) {
            if (entity == null || !entity.isValid() || entity instanceof Player) {
                continue;
            }
            if (!(entity instanceof LivingEntity)) {
                continue;
            }

            EntityType existingType = entity.getType();
            String existingName = existingType.name().toUpperCase(Locale.ROOT);
            if (!limiter.protectedEntities.contains(existingName)) {
                totalLivingCount++;
            }
            if (existingType == type) {
                sameTypeCount++;
            }

            if ((limiter.maxSameTypePerChunk > 0 && sameTypeCount >= limiter.maxSameTypePerChunk)
                    || (limiter.maxMobsPerChunk > 0 && totalLivingCount >= limiter.maxMobsPerChunk)) {
                event.setCancelled(true);
                DebugLogger.debug("SpawnLimiter", "Cancelled spawn of " + typeName + " at chunk ["
                        + chunk.getWorld().getName() + ": " + chunk.getX() + "," + chunk.getZ()
                        + "] (sameType=" + sameTypeCount + "/" + limiter.maxSameTypePerChunk
                        + ", totalMobs=" + totalLivingCount + "/" + limiter.maxMobsPerChunk + ")");
                return;
            }
        }
    }
}
