package com.fabian.xclearlag.managers;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import com.fabian.xclearlag.utils.DebugLogger;

import java.util.*;

/**
 * Clean container for modular plugin settings.
 */
public class XConfig {

    public final GeneralSettings general;
    public final TpsSettings tps;
    public final ManualClearSettings manualClear;
    public final OptimizationsSettings optimizations;
    public final SpawnLimiterSettings spawnLimiter;
    public final Set<String> disabledWorldsLower;
    public final Map<String, TaskConfig> tasks = new HashMap<>();

    public XConfig(FileConfiguration config) {
        this.general = new GeneralSettings(
            config.getString("prefix", "&8[&bX-ClearLag&8] &7"),
            config.getString("language", "en"),
            config.getStringList("worlds.blacklist"),
            config.getBoolean("updates.check", true),
            config.getBoolean("debug", false),
            config.getBoolean("metrics", true),
            config.getBoolean("bossbar.enabled", false),
            config.getString("bossbar.color", "RED"),
            config.getString("bossbar.style", "SOLID"),
            config.getString("bossbar.title", "&e&lCleaning in &c&l%time%s")
        );

        Set<String> worldSet = new HashSet<>();
        for (String w : this.general.disabledWorlds) {
            if (w != null && !w.trim().isEmpty()) {
                worldSet.add(w.trim().toLowerCase(Locale.ROOT));
            }
        }
        this.disabledWorldsLower = Collections.unmodifiableSet(worldSet);

        this.tps = new TpsSettings(
            config.getBoolean("tps-check.enabled", true),
            config.getDouble("tps-check.threshold", 16.0),
            Math.max(1, config.getInt("tps-check.interval", 10)),
            config.getStringList("tps-check.task-to-run"),
            Math.max(0L, config.getLong("tps-check.cooldown-seconds", 60)) * 1000L,
            Math.max(1, config.getInt("tps-check.consecutive-checks-before-trigger", 3))
        );

        this.manualClear = new ManualClearSettings(
            config.getBoolean("manual-clear.enabled", true),
            config.getStringList("manual-clear.tasks"),
            config.getBoolean("manual-clear.allow-specific", true),
            config.getBoolean("manual-clear.broadcast", true),
            config.getBoolean("manual-clear.ignore-min-players", true),
            config.getBoolean("manual-clear.instant", true),
            Math.max(0, config.getInt("manual-clear.cooldown", 30))
        );

        this.optimizations = new OptimizationsSettings(
            Math.max(0, config.getInt("optimizations.batch-size", 100)),
            Math.max(1, config.getInt("optimizations.chunks-per-tick", 40))
        );

        this.spawnLimiter = new SpawnLimiterSettings(
            config.getBoolean("spawn-limiter.enabled", false),
            Math.max(0, config.getInt("spawn-limiter.max-mobs-per-chunk", 30)),
            Math.max(0, config.getInt("spawn-limiter.max-same-type-per-chunk", 12)),
            normalizeUpperSet(config.getStringList("spawn-limiter.ignored-reasons")),
            normalizeUpperSet(config.getStringList("spawn-limiter.protected-entities")),
            normalizeUpperSet(config.getStringList("spawn-limiter.limited-entities"))
        );

        ConfigurationSection taskSection = config.getConfigurationSection("tasks");
        if (taskSection != null) {
            for (String key : taskSection.getKeys(false)) {
                ConfigurationSection section = taskSection.getConfigurationSection(key);
                if (section != null) {
                    tasks.put(key.toLowerCase(Locale.ROOT), new TaskConfig(section));
                }
            }
        }
        DebugLogger.debug("XConfig", "Parsed " + tasks.size() + " tasks, TPS enabled=" + tps.enabled
                + ", ManualClear enabled=" + manualClear.enabled
                + ", SpawnLimiter enabled=" + spawnLimiter.enabled
                + ", BatchSize=" + optimizations.batchSize
                + ", ChunksPerTick=" + optimizations.chunksPerTick);
    }

    public boolean isWorldDisabled(String worldName) {
        return worldName != null && disabledWorldsLower.contains(worldName.toLowerCase(Locale.ROOT));
    }

    private static Set<String> normalizeUpperSet(List<String> raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptySet();
        Set<String> out = new HashSet<>();
        for (String item : raw) {
            if (item != null && !item.trim().isEmpty()) {
                out.add(item.trim().toUpperCase(Locale.ROOT));
            }
        }
        return Collections.unmodifiableSet(out);
    }

    public static class SpawnLimiterSettings {
        public final boolean enabled;
        public final int maxMobsPerChunk;
        public final int maxSameTypePerChunk;
        public final Set<String> ignoredReasons;
        public final Set<String> protectedEntities;
        public final Set<String> limitedEntities;

        public SpawnLimiterSettings(boolean enabled, int maxMobsPerChunk, int maxSameTypePerChunk,
                                    Set<String> ignoredReasons, Set<String> protectedEntities,
                                    Set<String> limitedEntities) {
            this.enabled = enabled;
            this.maxMobsPerChunk = maxMobsPerChunk;
            this.maxSameTypePerChunk = maxSameTypePerChunk;
            this.ignoredReasons = ignoredReasons;
            this.protectedEntities = protectedEntities;
            this.limitedEntities = limitedEntities;
        }
    }

    public static class OptimizationsSettings {
        public final int batchSize;
        public final int chunksPerTick;

        public OptimizationsSettings(int batchSize, int chunksPerTick) {
            this.batchSize = batchSize;
            this.chunksPerTick = chunksPerTick;
        }
    }

    public static class TaskConfig {
        public final boolean enabled;
        public final int interval;
        public final int minPlayers;
        public final boolean removeDrops;
        public final boolean protectNamed;
        public final boolean protectEnchantedItems;
        public final boolean protectLoreItems;
        public final boolean smartClearEnabled;
        public final int smartClearMinEntitiesPerChunk;
        public final int smartClearMinItemsPerChunk;
        public final boolean protectLeashed;
        public final boolean protectNearPlayer;
        public final int nearPlayerRadius;
        public final List<Integer> countdown;
        public final List<String> entities;
        public final List<String> protectedEntities;
        public final List<String> commands;
        public final Map<Integer, List<String>> countdownCommands = new HashMap<>();

        public TaskConfig(ConfigurationSection section) {
            this.enabled = section.getBoolean("enabled", true);
            this.interval = Math.max(1, section.getInt("interval", 300));
            this.minPlayers = Math.max(0, section.getInt("min-players", 0));
            this.removeDrops = section.getBoolean("remove-drops", true);
            this.protectNamed = section.getBoolean("protect-named", true);
            this.protectEnchantedItems = section.getBoolean("protect-enchanted-items", true);
            this.protectLoreItems = section.getBoolean("protect-lore-items", true);
            this.smartClearEnabled = section.getBoolean("smart-clear.enabled", false);
            this.smartClearMinEntitiesPerChunk = Math.max(0, section.getInt("smart-clear.min-entities-per-chunk", 15));
            this.smartClearMinItemsPerChunk = Math.max(0, section.getInt("smart-clear.min-items-per-chunk", 10));
            this.protectLeashed = section.getBoolean("protect-leashed", true);
            this.protectNearPlayer = section.getBoolean("protect-near-player", false);
            this.nearPlayerRadius = Math.max(0, section.getInt("near-player-radius", 16));
            this.countdown = section.getIntegerList("countdown");
            this.entities = normalizeUpperList(section.getStringList("entities"));
            this.protectedEntities = normalizeUpperList(section.getStringList("protected-entities"));
            this.commands = section.getStringList("commands");

            ConfigurationSection ccSection = section.getConfigurationSection("countdown-commands");
            if (ccSection != null) {
                for (String sec : ccSection.getKeys(false)) {
                    try {
                        countdownCommands.put(Integer.parseInt(sec), ccSection.getStringList(sec));
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        private static List<String> normalizeUpperList(List<String> raw) {
            if (raw == null || raw.isEmpty()) return Collections.emptyList();
            List<String> out = new ArrayList<>(raw.size());
            for (String item : raw) {
                if (item != null && !item.trim().isEmpty()) {
                    out.add(item.trim().toUpperCase(Locale.ROOT));
                }
            }
            return Collections.unmodifiableList(out);
        }
    }
}