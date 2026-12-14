package com.fabian.xclearlag.commands;

import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.scheduler.ServerSupport;
import com.fabian.xclearlag.XClearlag;
import com.fabian.xclearlag.api.CleanupReason;
import com.fabian.xclearlag.api.CleanupService;
import com.fabian.xclearlag.api.events.XPostClearEvent;
import com.fabian.xclearlag.api.events.XPreClearEvent;
import com.fabian.xclearlag.managers.CleanupProcessor;
import com.fabian.xclearlag.managers.ConfigManager;
import com.fabian.xclearlag.managers.EntityScanner;
import com.fabian.xclearlag.managers.XConfig;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Orchestrates entity discovery, dry-run previews, and cleanup processing.
 * Thread-safe across Spigot/Paper (1.8.8-26.4+) and Folia.
 */
public class ClearExecutor implements CleanupService {

    private final XClearlag plugin;
    private final ConfigManager configManager;
    private final EntityScanner scanner;
    private final CleanupProcessor processor;

    public ClearExecutor(XClearlag plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.scanner = new EntityScanner(plugin, plugin.getSchedulerAdapter());
        this.processor = new CleanupProcessor(plugin.getSchedulerAdapter());
    }

    @Override
    public void execute(String taskName, XConfig.TaskConfig taskConfig, CleanupReason reason, CommandSender sender, Consumer<Integer> onComplete) {
        DebugLogger.debug("ClearExecutor", "Starting cleanup: task=" + taskName + ", reason=" + reason + ", disabledWorlds=" + configManager.get().general.disabledWorlds);

        XPreClearEvent preEvent = new XPreClearEvent(taskName, taskConfig, sender);
        Bukkit.getPluginManager().callEvent(preEvent);
        if (preEvent.isCancelled()) {
            DebugLogger.debug("ClearExecutor", "Cleanup cancelled by PreClearEvent for task: " + taskName);
            if (onComplete != null) onComplete.accept(0);
            return;
        }

        XConfig globalConfig = configManager.get();
        int chunksPerTick = globalConfig.optimizations.chunksPerTick;
        int batchSize = globalConfig.optimizations.batchSize;

        preparePlayerSnapshots(taskConfig.protectNearPlayer, (playersByWorld) -> {
            Map<String, Boolean> smartChunkCache = taskConfig.smartClearEnabled ? new ConcurrentHashMap<>() : null;
            scanner.scan(chunksPerTick, globalConfig.general.disabledWorlds,
                    (entity) -> shouldRemove(entity, taskConfig, playersByWorld, smartChunkCache),
                    (found) -> processor.process(found, batchSize, (removed) -> {
                        XPostClearEvent postEvent = new XPostClearEvent(taskName, taskConfig, removed);
                        Bukkit.getPluginManager().callEvent(postEvent);
                        DebugLogger.debug("ClearExecutor", "Cleanup finished for task '" + taskName + "': " + removed + " entities removed.");
                        if (onComplete != null) onComplete.accept(removed);
                    }));
        });
    }

    /**
     * Runs a non-destructive dry-run scan for the given task without removing entities or firing cleanup events.
     */
    public void preview(String taskName, XConfig.TaskConfig taskConfig, Consumer<PreviewResult> onComplete) {
        DebugLogger.debug("ClearExecutor", "Starting dry-run preview for task: " + taskName);

        XConfig globalConfig = configManager.get();
        int chunksPerTick = globalConfig.optimizations.chunksPerTick;

        preparePlayerSnapshots(taskConfig.protectNearPlayer, (playersByWorld) -> {
            Map<String, Boolean> smartChunkCache = taskConfig.smartClearEnabled ? new ConcurrentHashMap<>() : null;
            scanner.scan(chunksPerTick, globalConfig.general.disabledWorlds,
                    (entity) -> shouldRemove(entity, taskConfig, playersByWorld, smartChunkCache),
                    (found) -> {
                        int itemCount = 0;
                        int otherCount = 0;
                        Map<String, Integer> rawCounts = new HashMap<>();

                        for (Entity entity : found) {
                            if (entity == null || !entity.isValid()) continue;
                            if (entity instanceof Item) {
                                itemCount++;
                                ItemStack stack = ((Item) entity).getItemStack();
                                String label = stack != null ? "ITEM:" + stack.getType().name() : "DROPPED_ITEM";
                                rawCounts.merge(label, 1, Integer::sum);
                            } else {
                                otherCount++;
                                rawCounts.merge(entity.getType().name(), 1, Integer::sum);
                            }
                        }

                        List<Map.Entry<String, Integer>> entries = new ArrayList<>(rawCounts.entrySet());
                        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

                        Map<String, Integer> sortedCounts = new LinkedHashMap<>(entries.size());
                        for (Map.Entry<String, Integer> entry : entries) {
                            sortedCounts.put(entry.getKey(), entry.getValue());
                        }

                        int total = itemCount + otherCount;
                        DebugLogger.debug("ClearExecutor", "Preview finished for task '" + taskName + "': total=" + total);
                        if (onComplete != null) {
                            onComplete.accept(new PreviewResult(taskName, total, itemCount, otherCount, sortedCounts));
                        }
                    });
        });
    }

    /**
     * Snapshots online player coordinates per world safely across Bukkit/Paper and Folia.
     */
    public void preparePlayerSnapshots(boolean needed, Consumer<Map<String, List<PlayerSnapshot>>> callback) {
        if (!needed) {
            callback.accept(Collections.emptyMap());
            return;
        }
        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) {
            callback.accept(Collections.emptyMap());
            return;
        }

        if (!ServerSupport.isFolia()) {
            callback.accept(snapshotOnlinePlayersByWorldSync(players));
            return;
        }

        // On Folia, read each player's location strictly on their own EntityScheduler thread
        Map<String, List<PlayerSnapshot>> byWorld = new ConcurrentHashMap<>();
        List<Player> targets = new ArrayList<>(players);
        AtomicInteger remaining = new AtomicInteger(targets.size());
        AtomicBoolean completed = new AtomicBoolean(false);

        Runnable finish = () -> {
            if (completed.compareAndSet(false, true)) {
                callback.accept(byWorld);
            }
        };

        // Timeout guard (5 ticks) in case a player disconnects mid-snapshot
        SchedulerUtil.runTaskLater(plugin, finish, 5L);

        for (Player p : targets) {
            if (p == null || !p.isOnline()) {
                if (remaining.decrementAndGet() <= 0) {
                    finish.run();
                }
                continue;
            }
            SchedulerUtil.runForPlayer(plugin, p, () -> {
                try {
                    if (p.isOnline()) {
                        Location loc = p.getLocation();
                        String worldName = p.getWorld().getName();
                        byWorld.computeIfAbsent(worldName, k -> Collections.synchronizedList(new ArrayList<>()))
                                .add(new PlayerSnapshot(loc.getX(), loc.getY(), loc.getZ()));
                    }
                } finally {
                    if (remaining.decrementAndGet() <= 0) {
                        finish.run();
                    }
                }
            });
        }
    }

    public boolean shouldRemove(Entity entity, XConfig.TaskConfig taskConfig) {
        return shouldRemove(entity, taskConfig, Collections.emptyMap(),
                taskConfig.smartClearEnabled ? new ConcurrentHashMap<>() : null);
    }

    public boolean shouldRemove(Entity entity, XConfig.TaskConfig taskConfig,
                                Map<String, List<PlayerSnapshot>> playersByWorld) {
        return shouldRemove(entity, taskConfig, playersByWorld,
                taskConfig.smartClearEnabled ? new ConcurrentHashMap<>() : null);
    }

    private boolean shouldRemove(Entity entity, XConfig.TaskConfig taskConfig,
                                 Map<String, List<PlayerSnapshot>> playersByWorld,
                                 Map<String, Boolean> smartChunkCache) {
        if (entity == null || !entity.isValid()) return false;
        if (entity instanceof Player) return false;

        if (taskConfig.protectNearPlayer && playersByWorld != null && !playersByWorld.isEmpty()) {
            List<PlayerSnapshot> worldPlayers = playersByWorld.get(entity.getWorld().getName());
            if (worldPlayers != null && !worldPlayers.isEmpty()) {
                double radiusSquared = (double) taskConfig.nearPlayerRadius * taskConfig.nearPlayerRadius;
                Location entityLoc = entity.getLocation();
                double ex = entityLoc.getX();
                double ey = entityLoc.getY();
                double ez = entityLoc.getZ();
                synchronized (worldPlayers) {
                    for (PlayerSnapshot ps : worldPlayers) {
                        double dx = ps.x - ex;
                        double dy = ps.y - ey;
                        double dz = ps.z - ez;
                        if ((dx * dx + dy * dy + dz * dz) <= radiusSquared) {
                            return false;
                        }
                    }
                }
            }
        }

        if (smartChunkCache != null && !isChunkOverSmartThreshold(entity, taskConfig, smartChunkCache)) {
            return false;
        }

        // Items
        if (entity instanceof Item) {
            if (!taskConfig.removeDrops) return false;
            Item item = (Item) entity;
            ItemStack stack = item.getItemStack();
            if (stack == null) return false;

            String typeName = stack.getType().name();
            if (taskConfig.protectedEntities.contains(typeName)) return false;

            ItemMeta meta = stack.hasItemMeta() ? stack.getItemMeta() : null;
            if (taskConfig.protectNamed && meta != null && meta.hasDisplayName()) {
                return false;
            }
            if (taskConfig.protectEnchantedItems && isEnchanted(stack, meta)) {
                return false;
            }
            if (taskConfig.protectLoreItems && meta != null && meta.hasLore()) {
                return false;
            }
            return true;
        }

        // Mobs / Other entities
        String typeName = entity.getType().name();
        if (taskConfig.protectedEntities.contains(typeName)) return false;

        if (taskConfig.protectNamed && entity.getCustomName() != null) {
            return false;
        }

        if (taskConfig.protectLeashed && entity instanceof LivingEntity) {
            if (((LivingEntity) entity).isLeashed()) {
                return false;
            }
        }

        return taskConfig.entities.contains(typeName) || taskConfig.entities.contains("ALL");
    }

    private static boolean isEnchanted(ItemStack stack, ItemMeta meta) {
        if (!stack.getEnchantments().isEmpty()) {
            return true;
        }
        if (meta != null && meta.hasEnchants()) {
            return true;
        }
        if (meta instanceof EnchantmentStorageMeta) {
            return !((EnchantmentStorageMeta) meta).getStoredEnchants().isEmpty();
        }
        return false;
    }

    private static boolean isChunkOverSmartThreshold(Entity entity, XConfig.TaskConfig taskConfig, Map<String, Boolean> cache) {
        Chunk chunk = entity.getLocation().getChunk();
        String key = chunk.getWorld().getName() + ":" + chunk.getX() + ":" + chunk.getZ();
        Boolean cached = cache.get(key);
        if (cached != null) {
            return cached;
        }

        int items = 0;
        int nonPlayerEntities = 0;
        for (Entity ce : chunk.getEntities()) {
            if (ce == null || !ce.isValid() || ce instanceof Player) continue;
            nonPlayerEntities++;
            if (ce instanceof Item) {
                items++;
            }
        }

        boolean overEntities = taskConfig.smartClearMinEntitiesPerChunk > 0
                && nonPlayerEntities >= taskConfig.smartClearMinEntitiesPerChunk;
        boolean overItems = taskConfig.smartClearMinItemsPerChunk > 0
                && items >= taskConfig.smartClearMinItemsPerChunk;
        boolean eligible = (taskConfig.smartClearMinEntitiesPerChunk <= 0 && taskConfig.smartClearMinItemsPerChunk <= 0)
                || overEntities || overItems;

        cache.put(key, eligible);
        return eligible;
    }

    private static Map<String, List<PlayerSnapshot>> snapshotOnlinePlayersByWorldSync(Collection<? extends Player> players) {
        Map<String, List<PlayerSnapshot>> byWorld = new HashMap<>();
        for (Player p : players) {
            if (p != null && p.isOnline()) {
                Location loc = p.getLocation();
                String worldName = p.getWorld().getName();
                byWorld.computeIfAbsent(worldName, k -> new ArrayList<>())
                        .add(new PlayerSnapshot(loc.getX(), loc.getY(), loc.getZ()));
            }
        }
        return byWorld;
    }

    public static final class PreviewResult {
        public final String taskName;
        public final int total;
        public final int items;
        public final int otherEntities;
        public final Map<String, Integer> countsByType;

        public PreviewResult(String taskName, int total, int items, int otherEntities, Map<String, Integer> countsByType) {
            this.taskName = taskName;
            this.total = total;
            this.items = items;
            this.otherEntities = otherEntities;
            this.countsByType = Collections.unmodifiableMap(countsByType);
        }
    }

    public static final class PlayerSnapshot {
        final double x;
        final double y;
        final double z;

        PlayerSnapshot(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
