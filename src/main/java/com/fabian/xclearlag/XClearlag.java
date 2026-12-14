package com.fabian.xclearlag;

import com.fabian.xapi.XAPI;
import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.listeners.CommandFilterListener;
import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.scheduler.ServerSupport;
import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xclearlag.api.XClearlagAPI;
import com.fabian.xclearlag.bootstrap.XAPIBootstrapper;
import com.fabian.xclearlag.commands.ClearExecutor;
import com.fabian.xclearlag.commands.CommandDispatcher;
import com.fabian.xclearlag.commands.XClearlagCommand;
import com.fabian.xclearlag.hooks.XPlaceholderExpansion;
import com.fabian.xclearlag.managers.BossBarManager;
import com.fabian.xclearlag.managers.CleanupNotifier;
import com.fabian.xclearlag.managers.ConfigManager;
import com.fabian.xclearlag.managers.DependencyManager;
import com.fabian.xclearlag.managers.LanguageManager;
import com.fabian.xclearlag.managers.TaskManager;
import com.fabian.xclearlag.managers.TpsCleanupService;
import com.fabian.xclearlag.metrics.Metrics;
import com.fabian.xclearlag.utils.DebugLogger;
import com.fabian.xclearlag.utils.TPSMonitor;
import com.fabian.xclearlag.utils.scheduler.SchedulerAdapter;
import com.fabian.xclearlag.utils.scheduler.XAPISchedulerAdapter;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;

/**
 * Main plugin class for X-Clearlag.
 * Fully integrated with X-API shared utilities.
 */
public class XClearlag extends JavaPlugin {

    private static final int SPIGOT_RESOURCE_ID = 132713;
    private static final int BSTATS_SERVICE_ID = 31665;

    private static XClearlag instance;

    public static XClearlag getInstance() {
        return instance;
    }

    public void logInfo(String message) {
        XAPI.log(this, message);
    }

    public void logWarning(String message) {
        XAPI.logWarning(this, message);
    }

    public void logError(String message) {
        XAPI.logError(this, message);
    }

    private ConfigManager configManager;
    private LanguageManager languageManager;
    private TaskManager taskManager;
    private UpdateChecker updateChecker;
    private TPSMonitor tpsMonitor;
    private Object tpsMonitorTask;
    private TpsCleanupService tpsCleanupService;
    private SchedulerAdapter schedulerAdapter;

    private Metrics metricsTracker;
    private com.fabian.xapi.metrics.Metrics bStatsMetrics;
    private CommandDispatcher commandDispatcher;
    private ClearExecutor clearExecutor;
    private BossBarManager bossBarManager;
    private CleanupNotifier cleanupNotifier;
    private CommandFilterListener commandFilterListener;

    private boolean xapiReady = false;

    @Override
    public void onLoad() {
        this.xapiReady = XAPIBootstrapper.ensurePresent(this);
    }

    @Override
    public void onEnable() {
        if (!xapiReady) {
            this.xapiReady = XAPIBootstrapper.ensurePresentOnEnable(this);
        }
        if (!xapiReady) {
            getLogger().severe("X-API is not loaded yet. Disabling X-Clearlag until the server restarts.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        instance = this;
        DebugLogger.init(this);

        try {
            this.configManager = new ConfigManager(this);
            configManager.load();
            DebugLogger.debug("Config", "ConfigManager initialized");
        } catch (Exception e) {
            DebugLogger.debug("Config", "Failed to initialize config managers", e);
            e.printStackTrace();
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        DebugLogger.debug("Dependency", "Initializing DependencyManager...");
        new DependencyManager(this).loadDependencies();

        try {
            DebugLogger.debug("Init", "Instance set, initializing API...");
            XClearlagAPI.init(this);

            DebugLogger.debug("Init", "Initializing scheduler...");
            initScheduler();

            DebugLogger.debug("Init", "Initializing LanguageManager...");
            languageManager = new LanguageManager(this);
            languageManager.load();
            DebugLogger.debug("Init", "LanguageManager initialized");

            DebugLogger.debug("Init", "Initializing TaskManager...");
            taskManager = new TaskManager(this);

            DebugLogger.debug("Init", "Initializing services...");
            initServices();

            DebugLogger.debug("Init", "Initializing commands...");
            initCommands();

            if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
                new XPlaceholderExpansion(this).register();
                DebugLogger.debug("PAPI", "PlaceholderAPI expansion registered");
            } else {
                DebugLogger.debug("PAPI", "PlaceholderAPI not found, skipping expansion");
            }

        } catch (Exception e) {
            DebugLogger.debug("Init", "Failed to initialize managers", e);
            e.printStackTrace();
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        // Always initialize UpdateChecker so /xcl update never hits NPE
        this.updateChecker = XAPI.createUpdateChecker(this, SPIGOT_RESOURCE_ID,
                key -> languageManager != null ? languageManager.get(key) : null);
        if (configManager.get().general.checkUpdates) {
            DebugLogger.debug("Update", "Update checker enabled, scheduling check");
            SchedulerUtil.runAsyncDelayed(this, () -> updateChecker.checkForUpdates(), 100L);
        }

        // Hide own namespaced commands from tab-completion (1.13+) via X-API CommandFilterListener
        this.commandFilterListener = new CommandFilterListener(
                this,
                Arrays.asList("xclearlag", "x-clearlag"),
                false,
                false,
                false,
                false,
                null,
                null
        );

        // Per-chunk soft spawn limiter (controlled dynamically via config spawn-limiter.enabled)
        getServer().getPluginManager().registerEvents(
                new com.fabian.xclearlag.listeners.ChunkSpawnLimiterListener(configManager), this);

        // Register update notification listener
        getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onPlayerJoin(PlayerJoinEvent event) {
                Player player = event.getPlayer();
                if (!player.isOp() && !player.hasPermission("xclearlag.admin")) return;
                if (configManager == null || !configManager.get().general.notifyUpdatesOnJoin) return;
                if (updateChecker == null || !updateChecker.isUpdateAvailable()) return;

                DebugLogger.debug("UpdateListener", "Notifying admin " + player.getName() + " about update");
                String current = getDescription().getVersion();
                String latest = updateChecker.getLatestVersion();
                TextUtil.sendMessage(player, languageManager.getWithContext(player, "update-available",
                        "%current%", current, "%latest%", latest));
                TextUtil.sendMessage(player, languageManager.getWithContext(player, "update-download",
                        "%url%", updateChecker.getDownloadUrl()));
            }
        }, this);

        setupMetrics();

        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-Clearlag&8] &7----------------------------------------------"));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-Clearlag&8]   &aEnabled v" + getDescription().getVersion() + "! Lag is now managed."));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-Clearlag&8]   &7Language: &f" + configManager.get().general.language.toUpperCase()
                        + " &8| &7Platform: &f" + ServerSupport.getServerType()));
        Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(
                "&8[&bX-Clearlag&8] &7----------------------------------------------"));
    }

    private void initServices() {
        DebugLogger.debug("Services", "Creating TPSMonitor...");
        tpsMonitor = new TPSMonitor();
        tpsMonitorTask = schedulerAdapter.runTaskTimer(tpsMonitor, 1L, 1L);
        DebugLogger.debug("Services", "TPSMonitor scheduled (every tick).");

        commandDispatcher = new CommandDispatcher(this);
        bossBarManager = new BossBarManager(this, configManager);
        cleanupNotifier = new CleanupNotifier(languageManager, bossBarManager, getLogger());

        metricsTracker = new Metrics(tpsMonitor);
        clearExecutor = new ClearExecutor(this, configManager);
        DebugLogger.debug("Services", "ClearExecutor and Metrics created.");

        DebugLogger.debug("Services", "Loading tasks...");
        taskManager.loadTasks();

        tpsCleanupService = new TpsCleanupService(this, configManager, tpsMonitor, taskManager, schedulerAdapter);
        tpsCleanupService.start();
        DebugLogger.debug("Services", "TpsCleanupService started.");
    }

    private void initCommands() {
        DebugLogger.debug("Command", "Registering commands...");
        XClearlagCommand commandHandler = new XClearlagCommand(this);
        PluginCommand xclCmd = getCommand("xcl");
        if (xclCmd != null) {
            xclCmd.setExecutor(commandHandler);
            xclCmd.setTabCompleter(commandHandler);
        }
    }

    @Override
    public void onDisable() {
        try {
            DebugLogger.debug("Init", "Plugin disabling...");
        } catch (Throwable ignored) {}

        if (taskManager != null) {
            try { taskManager.stopAll(); } catch (Throwable ignored) {}
        }
        if (tpsCleanupService != null) {
            try { tpsCleanupService.stop(); } catch (Throwable ignored) {}
        }
        if (tpsMonitorTask != null) {
            try { SchedulerUtil.cancelTask(tpsMonitorTask); } catch (Throwable ignored) {}
            tpsMonitorTask = null;
        }
        if (bossBarManager != null) {
            try { bossBarManager.hide(); } catch (Throwable ignored) {}
        }
        if (commandFilterListener != null) {
            try { commandFilterListener.unregister(); } catch (Throwable ignored) {}
            commandFilterListener = null;
        }
        if (bStatsMetrics != null) {
            try { bStatsMetrics.shutdown(); } catch (Throwable ignored) {}
            bStatsMetrics = null;
        }
        try {
            DebugLogger.shutdown(this);
        } catch (Throwable ignored) {}

        sendDisableBanner("&8[&bX-Clearlag&8] &7----------------------------------------------");
        sendDisableBanner("&8[&bX-Clearlag&8]   &cDisabled v" + getDescription().getVersion() + "! Out.");
        sendDisableBanner("&8[&bX-Clearlag&8] &7----------------------------------------------");
    }

    private void sendDisableBanner(String line) {
        try {
            Bukkit.getConsoleSender().sendMessage(TextUtil.translateColors(line));
        } catch (Throwable ignored) {
            Bukkit.getConsoleSender().sendMessage(org.bukkit.ChatColor.translateAlternateColorCodes('&', line));
        }
    }

    private void setupMetrics() {
        if (configManager.get().general.metrics) {
            try {
                this.bStatsMetrics = XAPI.createMetrics(this, BSTATS_SERVICE_ID);
            } catch (Exception e) {
                logWarning("Could not start bStats Metrics: " + e.getMessage());
            }
        }
    }

    public void reload() {
        try {
            DebugLogger.debug("Reload", "Reloading X-Clearlag...");
            configManager.load();
            languageManager.load();
            taskManager.loadTasks();
            if (tpsCleanupService != null) {
                tpsCleanupService.stop();
                tpsCleanupService.start();
            }
            DebugLogger.debug("Reload", "Reload complete.");
            logInfo("&aX-Clearlag reloaded successfully.");
        } catch (Exception e) {
            logError("Failed to reload plugin: " + e.getMessage());
        }
    }

    private void initScheduler() {
        this.schedulerAdapter = new XAPISchedulerAdapter(this);
        if (ServerSupport.isFolia()) {
            logInfo("&bFolia/Canvas &fdetected&a! Using &fX-API SchedulerUtil&a.");
        } else {
            logInfo("&f" + ServerSupport.getServerType() + " &fdetected&7! Using &fX-API SchedulerUtil&7.");
        }
    }

    public SchedulerAdapter getSchedulerAdapter() { return schedulerAdapter; }
    public ConfigManager getConfigManager() { return configManager; }
    public LanguageManager getLanguageManager() { return languageManager; }
    public TaskManager getTaskManager() { return taskManager; }
    public UpdateChecker getUpdateChecker() { return updateChecker; }
    public TPSMonitor getTpsMonitor() { return tpsMonitor; }
    public Metrics getMetricsTracker() { return metricsTracker; }
    public CommandDispatcher getCommandDispatcher() { return commandDispatcher; }
    public ClearExecutor getClearExecutor() { return clearExecutor; }
    public BossBarManager getBossBarManager() { return bossBarManager; }
    public CleanupNotifier getCleanupNotifier() { return cleanupNotifier; }
}
