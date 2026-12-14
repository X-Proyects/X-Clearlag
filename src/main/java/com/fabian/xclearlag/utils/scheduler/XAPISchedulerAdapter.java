package com.fabian.xclearlag.utils.scheduler;

import com.fabian.xapi.scheduler.SchedulerUtil;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

/**
 * SchedulerAdapter implementation backed by X-API's unified Folia/Bukkit SchedulerUtil.
 */
public class XAPISchedulerAdapter implements SchedulerAdapter {

    private final Plugin plugin;

    public XAPISchedulerAdapter(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void runTask(Runnable runnable) {
        SchedulerUtil.runTask(plugin, runnable);
    }

    @Override
    public void runTaskLater(Runnable runnable, long delay) {
        SchedulerUtil.runTaskLater(plugin, runnable, delay);
    }

    @Override
    public Object runTaskTimer(Runnable runnable, long delay, long period) {
        return SchedulerUtil.runTaskTimer(plugin, runnable, delay, period);
    }

    @Override
    public void runTaskAsync(Runnable runnable) {
        SchedulerUtil.runAsync(plugin, runnable);
    }

    @Override
    public void runTaskOnEntity(Entity entity, Runnable runnable) {
        SchedulerUtil.runAtEntity(plugin, entity, runnable);
    }

    @Override
    public void cancelTask(Object task) {
        SchedulerUtil.cancelTask(task);
    }
}
