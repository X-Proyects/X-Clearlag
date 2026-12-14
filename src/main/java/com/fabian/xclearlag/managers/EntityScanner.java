package com.fabian.xclearlag.managers;

import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.scheduler.ServerSupport;
import com.fabian.xclearlag.utils.DebugLogger;
import com.fabian.xclearlag.utils.scheduler.SchedulerAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Handles non-blocking entity discovery across all loaded worlds/chunks.
 * Uses RegionScheduler per chunk on Folia (1.20-26.4+) and throttled world scans on Spigot/Paper (1.8.8-26.4+).
 */
public class EntityScanner {

    private final Plugin plugin;
    private final SchedulerAdapter schedulerAdapter;

    public EntityScanner(Plugin plugin, SchedulerAdapter schedulerAdapter) {
        this.plugin = plugin;
        this.schedulerAdapter = schedulerAdapter;
    }

    public EntityScanner(SchedulerAdapter schedulerAdapter) {
        this(null, schedulerAdapter);
    }

    /**
     * Starts a non-blocking scan for entities matching the filter.
     *
     * @param chunksPerTick  Configured scan budget per tick.
     * @param disabledWorlds List of world names to ignore.
     * @param filter         Predicate to determine if an entity should be discovered.
     * @param onComplete     Callback with the list of found entities.
     */
    public void scan(int chunksPerTick, List<String> disabledWorlds, Predicate<Entity> filter, Consumer<List<Entity>> onComplete) {
        DebugLogger.debug("EntityScanner", "Starting entity scan (chunksPerTick=" + chunksPerTick
                + ", folia=" + ServerSupport.isFolia() + ", disabledWorlds=" + disabledWorlds + ")");

        if (ServerSupport.isFolia() && plugin != null && plugin.isEnabled()) {
            scanFoliaByRegion(chunksPerTick, disabledWorlds, filter, onComplete);
            return;
        }

        ScanTask taskLogic = new ScanTask(chunksPerTick, disabledWorlds, filter, onComplete, schedulerAdapter);
        if (taskLogic.isFinished()) {
            return;
        }
        Object task = schedulerAdapter.runTaskTimer(taskLogic, 0L, 1L);
        taskLogic.setTaskHandle(task);
    }

    private void scanFoliaByRegion(int chunksPerTick, List<String> disabledWorlds,
                                   Predicate<Entity> filter, Consumer<List<Entity>> onComplete) {
        Set<String> disabledLower = toLowerSet(disabledWorlds);
        Queue<Chunk> chunkQueue = new LinkedList<>();

        for (World world : Bukkit.getWorlds()) {
            if (world == null || disabledLower.contains(world.getName().toLowerCase(Locale.ROOT))) {
                continue;
            }
            try {
                Chunk[] loaded = world.getLoadedChunks();
                if (loaded != null) {
                    Collections.addAll(chunkQueue, loaded);
                }
            } catch (Throwable t) {
                DebugLogger.debug("EntityScanner", "Skipping world '" + world.getName() + "' during Folia chunk discovery: " + t.getMessage());
            }
        }

        if (chunkQueue.isEmpty()) {
            DebugLogger.debug("EntityScanner", "Folia scan complete: 0 loaded chunks to scan.");
            onComplete.accept(Collections.emptyList());
            return;
        }

        final int budgetPerTick = Math.max(1, chunksPerTick);
        final List<Entity> discovered = Collections.synchronizedList(new ArrayList<>());
        final AtomicInteger pendingRegions = new AtomicInteger(0);
        final AtomicBoolean allDispatched = new AtomicBoolean(false);
        final AtomicBoolean completed = new AtomicBoolean(false);
        final Object[] timerHandle = new Object[1];

        Runnable tryComplete = () -> {
            if (allDispatched.get() && pendingRegions.get() <= 0 && completed.compareAndSet(false, true)) {
                if (timerHandle[0] != null) {
                    schedulerAdapter.cancelTask(timerHandle[0]);
                }
                List<Entity> snapshot;
                synchronized (discovered) {
                    snapshot = new ArrayList<>(discovered);
                }
                DebugLogger.debug("EntityScanner", "Folia scan complete: " + snapshot.size() + " entities found.");
                onComplete.accept(snapshot);
            }
        };

        Runnable dispatchTask = () -> {
            if (completed.get() || !plugin.isEnabled()) {
                if (completed.compareAndSet(false, true)) {
                    if (timerHandle[0] != null) schedulerAdapter.cancelTask(timerHandle[0]);
                    onComplete.accept(Collections.emptyList());
                }
                return;
            }

            int dispatched = 0;
            while (dispatched < budgetPerTick && !chunkQueue.isEmpty()) {
                Chunk chunk = chunkQueue.poll();
                if (chunk == null || !chunk.isLoaded()) {
                    continue;
                }
                Location regionLoc = new Location(chunk.getWorld(), (chunk.getX() << 4) + 8.0, 64.0, (chunk.getZ() << 4) + 8.0);
                pendingRegions.incrementAndGet();
                dispatched++;

                SchedulerUtil.runRegion(plugin, regionLoc, () -> {
                    try {
                        if (chunk.isLoaded()) {
                            for (Entity entity : chunk.getEntities()) {
                                if (entity != null && entity.isValid() && filter.test(entity)) {
                                    discovered.add(entity);
                                }
                            }
                        }
                    } catch (Throwable t) {
                        DebugLogger.debug("EntityScanner", "Error scanning chunk [" + chunk.getX() + "," + chunk.getZ() + "]: " + t.getMessage());
                    } finally {
                        pendingRegions.decrementAndGet();
                        tryComplete.run();
                    }
                });
            }

            if (chunkQueue.isEmpty()) {
                allDispatched.set(true);
                if (timerHandle[0] != null) {
                    schedulerAdapter.cancelTask(timerHandle[0]);
                }
                tryComplete.run();
            }
        };

        timerHandle[0] = schedulerAdapter.runTaskTimer(dispatchTask, 0L, 1L);
    }

    private static Set<String> toLowerSet(List<String> list) {
        if (list == null || list.isEmpty()) return Collections.emptySet();
        Set<String> out = new HashSet<>(list.size());
        for (String item : list) {
            if (item != null && !item.trim().isEmpty()) {
                out.add(item.trim().toLowerCase(Locale.ROOT));
            }
        }
        return out;
    }

    private static class ScanTask implements Runnable {
        private final int limitPerTick;
        private final Set<String> disabledWorldsLower;
        private final Predicate<Entity> filter;
        private final Consumer<List<Entity>> onComplete;
        private final SchedulerAdapter schedulerAdapter;

        private Object taskHandle;
        private final Queue<World> worldQueue;
        private Iterator<Entity> currentEntityIterator;
        private final List<Entity> discoveredEntities = new ArrayList<>();
        private boolean finished = false;

        public ScanTask(int chunksPerTick, List<String> disabledWorlds, Predicate<Entity> filter, Consumer<List<Entity>> onComplete, SchedulerAdapter schedulerAdapter) {
            long scaled = (long) Math.max(1, chunksPerTick) * 100L;
            this.limitPerTick = (int) Math.min(Integer.MAX_VALUE, scaled);
            this.disabledWorldsLower = toLowerSet(disabledWorlds);
            this.filter = filter;
            this.onComplete = onComplete;
            this.schedulerAdapter = schedulerAdapter;
            this.worldQueue = new LinkedList<>(Bukkit.getWorlds());
            DebugLogger.debug("EntityScanner", "Scan queued for " + this.worldQueue.size() + " worlds (limitPerTick=" + this.limitPerTick + ").");

            if (!prepareNextWorld()) {
                finish();
            }
        }

        public boolean isFinished() {
            return finished;
        }

        private void finish() {
            if (finished) return;
            finished = true;
            DebugLogger.debug("EntityScanner", "Scan complete: " + discoveredEntities.size() + " entities found.");
            if (taskHandle != null) {
                schedulerAdapter.cancelTask(taskHandle);
            }
            onComplete.accept(discoveredEntities);
        }

        public void setTaskHandle(Object handle) {
            this.taskHandle = handle;
            if (finished && handle != null) {
                schedulerAdapter.cancelTask(handle);
            }
        }

        private boolean prepareNextWorld() {
            while (!worldQueue.isEmpty()) {
                World world = worldQueue.poll();
                if (world == null || disabledWorldsLower.contains(world.getName().toLowerCase(Locale.ROOT))) {
                    continue;
                }
                currentEntityIterator = new ArrayList<>(world.getEntities()).iterator();
                return true;
            }
            return false;
        }

        @Override
        public void run() {
            if (finished) return;

            try {
                int processed = 0;
                while (processed < limitPerTick) {
                    while (currentEntityIterator == null || !currentEntityIterator.hasNext()) {
                        if (!prepareNextWorld()) {
                            finish();
                            return;
                        }
                    }

                    Entity entity = currentEntityIterator.next();
                    if (entity != null && entity.isValid() && filter.test(entity)) {
                        discoveredEntities.add(entity);
                    }
                    processed++;
                }

                if ((currentEntityIterator == null || !currentEntityIterator.hasNext()) && worldQueue.isEmpty()) {
                    finish();
                }

            } catch (Exception e) {
                Bukkit.getConsoleSender().sendMessage("§c[X-ClearLag] Error scanning entities: " + e.getMessage());
                finish();
            }
        }
    }
}
