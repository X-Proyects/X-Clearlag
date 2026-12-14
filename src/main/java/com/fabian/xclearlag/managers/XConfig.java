package com.fabian.xclearlag.managers;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import com.fabian.xclearlag.utils.DebugLogger;

import java.util.*;

/**
 * Clean container for modular plugin settings with cross-version EntityType alias normalization (1.8.8 - 26.4+).
 */
public class XConfig {

    private static final Map<String, String[]> ENTITY_ALIASES = buildEntityAliases();

    private static Map<String, String[]> buildEntityAliases() {
        Map<String, String[]> map = new HashMap<>();
        registerAliasPair(map, "DROPPED_ITEM", "ITEM");
        registerAliasPair(map, "THROWN_EXP_BOTTLE", "EXPERIENCE_BOTTLE");
        registerAliasPair(map, "SNOWMAN", "SNOW_GOLEM");
        registerAliasPair(map, "MUSHROOM_COW", "MOOSHROOM");
        registerAliasPair(map, "LEASH_HITCH", "LEASH_KNOT");
        registerAliasPair(map, "LIGHTNING", "LIGHTNING_BOLT");
        registerAliasPair(map, "ENDER_CRYSTAL", "END_CRYSTAL");
        registerAliasPair(map, "FISHING_HOOK", "FISHING_BOBBER");
        registerAliasPair(map, "PIG_ZOMBIE", "ZOMBIFIED_PIGLIN");
        registerAliasPair(map, "MINECART_TNT", "TNT_MINECART");
        registerAliasPair(map, "MINECART_CHEST", "CHEST_MINECART");
        registerAliasPair(map, "MINECART_HOPPER", "HOPPER_MINECART");
        registerAliasPair(map, "MINECART_FURNACE", "FURNACE_MINECART");
        registerAliasPair(map, "MINECART_COMMAND", "COMMAND_BLOCK_MINECART");
        registerAliasPair(map, "MINECART_MOB_SPAWNER", "SPAWNER_MINECART");
        // In 1.20.5 - 1.21.4 Bukkit merged SPLASH_POTION and LINGERING_POTION into POTION
        map.put("SPLASH_POTION", new String[]{"POTION"});
        map.put("LINGERING_POTION", new String[]{"POTION"});
        map.put("POTION", new String[]{"SPLASH_POTION", "LINGERING_POTION"});
        return Collections.unmodifiableMap(map);
    }

    private static void registerAliasPair(Map<String, String[]> map, String legacyName, String modernName) {
        map.put(legacyName, new String[]{modernName});
        map.put(modernName, new String[]{legacyName});
    }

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
            config.getBoolean("updates.notify-on-join", true),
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
            normalizeUpperSet(config.getStringList("spawn-limiter.ignored-reasons"), false),
            normalizeUpperSet(config.getStringList("spawn-limiter.protected-entities"), true),
            normalizeUpperSet(config.getStringList("spawn-limiter.limited-entities"), true)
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

    private static Set<String> normalizeUpperSet(List<String> raw, boolean expandEntityAliases) {
        if (raw == null || raw.isEmpty()) return Collections.emptySet();
        Set<String> out = new HashSet<>();
        for (String item : raw) {
            if (item != null && !item.trim().isEmpty()) {
                String upper = item.trim().toUpperCase(Locale.ROOT);
                out.add(upper);
                if (expandEntityAliases) {
                    String[] aliases = ENTITY_ALIASES.get(upper);
                    if (aliases != null) {
                        Collections.addAll(out, aliases);
                    }
                }
            }
        }
        return Collections.unmodifiableSet(out);
    }

    private static List<String> normalizeUpperListWithAliases(List<String> raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        Set<String> unique = new LinkedHashSet<>();
        for (String item : raw) {
            if (item != null && !item.trim().isEmpty()) {
                String upper = item.trim().toUpperCase(Locale.ROOT);
                unique.add(upper);
                String[] aliases = ENTITY_ALIASES.get(upper);
                if (aliases != null) {
                    Collections.addAll(unique, aliases);
                }
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(unique));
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
            this.entities = normalizeUpperListWithAliases(section.getStringList("entities"));
            this.protectedEntities = normalizeUpperListWithAliases(section.getStringList("protected-entities"));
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
    }
}