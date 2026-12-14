package com.fabian.xclearlag.managers;

import com.fabian.xclearlag.api.CleanupReason;
import com.fabian.xclearlag.api.CleanupService;
import com.fabian.xclearlag.commands.CommandDispatcher;
import com.fabian.xclearlag.commands.SilentCommandSender;
import com.fabian.xclearlag.metrics.Metrics;
import com.fabian.xclearlag.utils.DebugLogger;
import com.fabian.xclearlag.utils.scheduler.SchedulerAdapter;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.Consumer;

/**
 * Orchestrates a specific cleanup task.
 * Responsibility: Countdown management and triggering services.
 */
public class ClearTask {

    private final String name;
    private final XConfig.TaskConfig config;

    private final CountdownManager countdownManager;
    private final CommandDispatcher commandDispatcher;
    private final CleanupNotifier notifier;
    private final CleanupService cleanupService;
    private final Metrics metricsTracker;
    private final LanguageManager languageManager;
    private final SchedulerAdapter schedulerAdapter;

    private Object task;
    private volatile boolean manualCountdownActive = false;
    private volatile boolean manualCountdownBroadcast = true;
    private volatile CommandSender manualCountdownSender = null;

    public ClearTask(JavaPlugin plugin, String name, XConfig.TaskConfig config,
                     CommandDispatcher commandDispatcher, CleanupNotifier notifier,
                     CleanupService cleanupService, Metrics metricsTracker,
                     LanguageManager languageManager, SchedulerAdapter schedulerAdapter) {
        this.name = name;
        this.config = config;
        this.commandDispatcher = commandDispatcher;
        this.notifier = notifier;
        this.cleanupService = cleanupService;
        this.metricsTracker = metricsTracker;
        this.languageManager = languageManager;
        this.schedulerAdapter = schedulerAdapter;
        this.countdownManager = new CountdownManager(config.interval, config.countdown);
        DebugLogger.debug("ClearTask", "Created task '" + name + "' (interval=" + config.interval + "s, entities=" + config.entities + ")");
    }

    public void start() {
        if (task != null) stop();
        DebugLogger.debug("ClearTask", "Starting task timer: " + name);

        task = schedulerAdapter.runTaskTimer(() -> {
            int online = Bukkit.getOnlinePlayers().size();
            if (!manualCountdownActive && online < config.minPlayers) {
                DebugLogger.debug("ClearTask", "Task '" + name + "' skipped: not enough players (" + online + " < " + config.minPlayers + ")");
                countdownManager.reset();
                notifier.hideUI(name);
                return;
            }

            int secondsLeft = countdownManager.decrement();

            List<String> specialCmds = config.countdownCommands.get(secondsLeft);
            if (specialCmds != null) {
                commandDispatcher.dispatch(specialCmds, Bukkit.getOnlinePlayers(), secondsLeft);
            }

            notifier.updateCountdown(name, secondsLeft, config.interval, countdownManager.getMaxWarningSeconds());

            if (secondsLeft <= 0) {
                DebugLogger.debug("ClearTask", "Countdown reached 0 for task '" + name + "', executing cleanup.");
                boolean wasManual = manualCountdownActive;
                CommandSender sender = wasManual && manualCountdownSender != null ? manualCountdownSender : new SilentCommandSender();
                boolean broadcast = !wasManual || manualCountdownBroadcast;
                CleanupReason reason = wasManual ? CleanupReason.MANUAL_TRIGGERED : CleanupReason.SCHEDULE_TRIGGERED;

                manualCountdownActive = false;
                manualCountdownSender = null;

                executeCleanup(sender, false, broadcast, reason);
                countdownManager.reset();
            }
        }, 20L, 20L);
    }

    /**
     * Triggers a countdown sequence (used when manual-clear.instant is false).
     */
    public boolean startManualCountdown(CommandSender sender, boolean broadcast) {
        if (!countdownManager.jumpToWarningWindow()) {
            return false;
        }
        this.manualCountdownSender = sender;
        this.manualCountdownBroadcast = broadcast;
        this.manualCountdownActive = true;
        return true;
    }

    public void executeCleanup(CommandSender sender, boolean silent, CleanupReason reason) {
        executeCleanup(sender, silent, true, reason, null);
    }

    public void executeCleanup(CommandSender sender, boolean silent, boolean broadcastToPlayers, CleanupReason reason) {
        executeCleanup(sender, silent, broadcastToPlayers, reason, null);
    }

    public void executeCleanup(CommandSender sender, boolean silent, boolean broadcastToPlayers,
                               CleanupReason reason, Consumer<Integer> callback) {
        DebugLogger.debug("ClearTask", "Executing cleanup: task=" + name + ", reason=" + reason + ", silent=" + silent + ", broadcast=" + broadcastToPlayers);
        if (!silent) {
            notifier.broadcast("clear-start", false, sender, broadcastToPlayers);
        } else {
            com.fabian.xapi.colors.TextUtil.sendMessage(Bukkit.getConsoleSender(), languageManager.getWithContext(null, "clear-start"));
        }

        cleanupService.execute(name, config, reason, sender, (removed) -> {
            metricsTracker.record(name, removed);
            DebugLogger.debug("ClearTask", "Task '" + name + "' cleanup complete: " + removed + " entities removed.");

            if (!silent) {
                String clearedMsg = languageManager.getWithContext(sender,
                        removed > 0 ? "cleared" : "cleared-none",
                        "%count%", String.valueOf(removed)
                );
                notifier.broadcast(clearedMsg, true, sender, broadcastToPlayers);
            } else {
                String clearedMsg = languageManager.getWithContext(null,
                        removed > 0 ? "cleared" : "cleared-none",
                        "%count%", String.valueOf(removed)
                );
                com.fabian.xapi.colors.TextUtil.sendMessage(Bukkit.getConsoleSender(), clearedMsg);
            }

            commandDispatcher.dispatch(config.commands, Bukkit.getOnlinePlayers(), 0);
            if (callback != null) {
                callback.accept(removed);
            }
        });
    }

    public void stop() {
        if (task != null) {
            schedulerAdapter.cancelTask(task);
            task = null;
            DebugLogger.debug("ClearTask", "Stopped task: " + name);
        }
        manualCountdownActive = false;
        manualCountdownSender = null;
        notifier.hideUI(name);
    }

    public String getName() { return name; }
    public XConfig.TaskConfig getConfig() { return config; }
    public CountdownManager getCountdownManager() { return countdownManager; }
}
