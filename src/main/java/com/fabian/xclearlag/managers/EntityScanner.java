package com.fabian.xclearlag.managers;

import com.fabian.xclearlag.utils.scheduler.SchedulerAdapter;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Handles non-blocking entity discovery across all loaded worlds/entities.
 */
public class EntityScanner {

    private final SchedulerAdapter schedulerAdapter;

    public EntityScanner(SchedulerAdapter schedulerAdapter) {
        this.schedulerAdapter = schedulerAdapter;
    }

    /**
     * Starts a non-blocking scan for entities matching the filter.
     *
     * @param chunksPerTick  Configured scan budget per tick (scaled safely to entity checks).
     * @param disabledWorlds List of world names to ignore.
     * @param filter         Predicate to determine if an entity should be discovered.
     * @param onComplete     Callback with the list of found entities.
     */
    public void scan(int chunksPerTick, List<String> disabledWorlds, Predicate<Entity> filter, Consumer<List<Entity>> onComplete) {
        DebugLogger.debug("EntityScanner", "Starting entity scan (chunksPerTick=" + chunksPerTick + ", disabledWorlds=" + disabledWorlds + ")");
        ScanTask taskLogic = new ScanTask(chunksPerTick, disabledWorlds, filter, onComplete, schedulerAdapter);
        if (taskLogic.isFinished()) {
            return;
        }
        Object task = schedulerAdapter.runTaskTimer(taskLogic, 0L, 1L);
        taskLogic.setTaskHandle(task);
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
            this.disabledWorldsLower = new HashSet<>();
            if (disabledWorlds != null) {
                for (String w : disabledWorlds) {
                    if (w != null) {
                        this.disabledWorldsLower.add(w.toLowerCase(Locale.ROOT));
                    }
                }
            }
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
