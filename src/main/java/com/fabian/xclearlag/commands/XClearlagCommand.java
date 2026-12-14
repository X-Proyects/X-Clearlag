package com.fabian.xclearlag.commands;

import com.fabian.xapi.XAPI;
import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.utils.CooldownUtil;
import com.fabian.xclearlag.XClearlag;
import com.fabian.xclearlag.api.CleanupReason;
import com.fabian.xclearlag.managers.ClearTask;
import com.fabian.xclearlag.managers.XConfig;
import com.fabian.xclearlag.metrics.Metrics;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Handles all subcommands for /xcl.
 */
public class XClearlagCommand implements CommandExecutor, TabCompleter {

    private static final String MANUAL_CLEAR_COOLDOWN_KEY = "manual-clear";
    private static final Set<EntityType> DEFAULT_PROTECTED_CHUNK_TYPES = EnumSet.of(
            EntityType.PLAYER,
            EntityType.VILLAGER,
            EntityType.ARMOR_STAND,
            EntityType.ITEM_FRAME,
            EntityType.PAINTING
    );

    private final XClearlag plugin;
    private final CooldownUtil cooldownManager = XAPI.createCooldownManager();
    private final SimpleDateFormat df = new SimpleDateFormat("HH:mm:ss");

    public XClearlagCommand(XClearlag plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        DebugLogger.debug("Command", "Command received: /xcl " + String.join(" ", args) + " from " + sender.getName());
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "help":
                sendHelp(sender);
                break;
            case "reload":
                handleReload(sender);
                break;
            case "clear":
                handleClear(sender, args);
                break;
            case "preview":
                handlePreview(sender, args);
                break;
            case "lag":
                handleLag(sender);
                break;
            case "tps":
                handleTps(sender);
                break;
            case "inspect":
                handleInspect(sender, args);
                break;
            case "clearchunk":
                handleClearChunk(sender, args);
                break;
            case "tpchunk":
                handleTpChunk(sender, args);
                break;
            case "update":
                handleUpdate(sender);
                break;
            case "stats":
                handleStats(sender);
                break;
            case "forcemessages":
                handleForceMessages(sender, args);
                break;
            case "debug":
                handleDebug(sender);
                break;
            default:
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "unknown-command"));
                break;
        }

        return true;
    }

    private void handleDebug(CommandSender sender) {
        if (!sender.hasPermission("xclearlag.admin.debug")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        if (sender instanceof Player) {
            Player player = (Player) sender;
            UUID current = DebugLogger.getDebugPlayer();
            if (current != null && current.equals(player.getUniqueId())) {
                plugin.getConfigManager().setDebugPlayer(null);
                TextUtil.sendMessage(player, plugin.getConfigManager().get().general.prefix + "&7Debug mode: &cdisabled");
            } else {
                plugin.getConfigManager().setDebugPlayer(player.getUniqueId());
                TextUtil.sendMessage(player, plugin.getConfigManager().get().general.prefix + "&7Debug mode: &aenabled &7(messages sent to you)");
            }
        } else {
            boolean currentDebug = plugin.getConfigManager().get().general.debug;
            plugin.getConfigManager().setDebug(!currentDebug);
            TextUtil.sendMessage(sender, plugin.getConfigManager().get().general.prefix
                    + "&7Debug mode: " + (!currentDebug ? "&aenabled &7(console)" : "&cdisabled"));
        }
    }

    private void handleForceMessages(CommandSender sender, String[] args) {
        if (!sender.hasPermission("xclearlag.admin.forcemessages")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        if (args.length < 2) {
            String currentLang = plugin.getLanguageManager().getActiveLanguage();
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-current", "%lang%", currentLang));
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-usage"));
            return;
        }

        String mode = args[1].toLowerCase(Locale.ROOT);
        String target = (args.length >= 3) ? args[2].toLowerCase(Locale.ROOT) : null;

        if (!mode.equals("new") && !mode.equals("keep")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-invalid-mode"));
            return;
        }

        if (target == null || target.isEmpty()) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-usage"));
            return;
        }

        if (mode.equals("keep")) {
            if (target.equals("all")) {
                int count = plugin.getLanguageManager().forceReloadAllMessages();
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-all", "%count%", String.valueOf(count)));
            } else {
                List<String> available = plugin.getLanguageManager().getAvailableLanguages();
                if (!available.contains(target)) {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "language-not-found", "%langs%", String.join(", ", available)));
                    return;
                }
                boolean isActive = target.equalsIgnoreCase(plugin.getLanguageManager().getActiveLanguage());
                plugin.getLanguageManager().forceReloadMessages(target);
                if (isActive) {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-success", "%lang%", target));
                } else {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-no-changes", "%lang%", target));
                }
            }
        } else {
            if (target.equals("all")) {
                int count = plugin.getLanguageManager().forceResetAllMessages();
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-reset-all", "%count%", String.valueOf(count)));
            } else {
                List<String> available = plugin.getLanguageManager().getAvailableLanguages();
                if (!available.contains(target)) {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "language-not-found", "%langs%", String.join(", ", available)));
                    return;
                }
                boolean isActive = target.equalsIgnoreCase(plugin.getLanguageManager().getActiveLanguage());
                plugin.getLanguageManager().forceResetMessages(target);
                if (isActive) {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-reset-success", "%lang%", target));
                } else {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "force-messages-reset-no-active", "%lang%", target));
                }
            }
        }
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("xclearlag.admin.reload")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }
        plugin.reload();
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "reload-success"));
    }

    private void handleClear(CommandSender sender, String[] args) {
        DebugLogger.debug("Command", "Handling clear command from " + sender.getName());
        if (!sender.hasPermission("xclearlag.admin.clear")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        XConfig config = plugin.getConfigManager().get();
        if (!config.manualClear.enabled) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "manual-clear-disabled"));
            return;
        }

        if (sender instanceof Player) {
            Player player = (Player) sender;
            if (cooldownManager.isOnCooldown(player, MANUAL_CLEAR_COOLDOWN_KEY, "xclearlag.admin.bypasscooldown")) {
                long remaining = cooldownManager.getRemainingSeconds(player.getUniqueId(), MANUAL_CLEAR_COOLDOWN_KEY);
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "cooldown", "%time%", String.valueOf(remaining)));
                return;
            }
        }

        if (args.length > 1) {
            if (!config.manualClear.allowSpecific) {
                TextUtil.sendMessage(sender, config.general.prefix + "&cTargeting specific tasks is disabled in manual-clear settings.");
                return;
            }
            String taskName = args[1].toLowerCase(Locale.ROOT);
            DebugLogger.debug("Command", "Clearing specific task: " + taskName);
            ClearTask task = plugin.getTaskManager().getTaskMap().get(taskName);
            if (task == null) {
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "invalid-task", "%task%", taskName));
                return;
            }

            if (!canRunForMinPlayers(sender, config, task)) {
                return;
            }

            applyCooldown(sender, config.manualClear.cooldown);
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "manual-clear-start", "%task%", task.getName()));
            triggerManualTask(sender, config, task);
        } else {
            if (config.manualClear.tasks.isEmpty()) {
                TextUtil.sendMessage(sender, config.general.prefix + "&cNo tasks configured for manual-clear in config.yml!");
                return;
            }

            List<ClearTask> targets = new ArrayList<>();
            for (String name : config.manualClear.tasks) {
                if (name == null) continue;
                ClearTask task = plugin.getTaskManager().getTaskMap().get(name.toLowerCase(Locale.ROOT));
                if (task != null) {
                    targets.add(task);
                }
            }

            if (targets.isEmpty()) {
                TextUtil.sendMessage(sender, config.general.prefix + "&cNone of the configured manual-clear tasks are enabled or valid.");
                return;
            }

            for (ClearTask task : targets) {
                if (!canRunForMinPlayers(sender, config, task)) {
                    return;
                }
            }

            applyCooldown(sender, config.manualClear.cooldown);
            DebugLogger.debug("Command", "Clearing all manual tasks: " + config.manualClear.tasks);
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "global-clear-start"));

            for (ClearTask task : targets) {
                triggerManualTask(sender, config, task);
            }
        }
    }

    private boolean canRunForMinPlayers(CommandSender sender, XConfig config, ClearTask task) {
        if (config.manualClear.ignoreMinPlayers) {
            return true;
        }
        int online = Bukkit.getOnlinePlayers().size();
        int required = task.getConfig().minPlayers;
        if (online < required) {
            TextUtil.sendMessage(sender, config.general.prefix
                    + "&cCannot run task '&f" + task.getName() + "&c': requires at least &e" + required + "&c online players.");
            return false;
        }
        return true;
    }

    private void triggerManualTask(CommandSender sender, XConfig config, ClearTask task) {
        boolean broadcast = config.manualClear.broadcast;
        if (!config.manualClear.instant && task.startManualCountdown(sender, broadcast)) {
            return;
        }
        task.executeCleanup(sender, false, broadcast, CleanupReason.MANUAL_TRIGGERED);
    }

    private void handlePreview(CommandSender sender, String[] args) {
        if (!sender.hasPermission("xclearlag.admin.preview")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        XConfig config = plugin.getConfigManager().get();
        String taskName;
        if (args.length > 1) {
            taskName = args[1].toLowerCase(Locale.ROOT);
        } else if (config.tasks.containsKey("clearlag")) {
            taskName = "clearlag";
        } else if (!config.manualClear.tasks.isEmpty() && config.manualClear.tasks.get(0) != null) {
            taskName = config.manualClear.tasks.get(0).toLowerCase(Locale.ROOT);
        } else if (!config.tasks.isEmpty()) {
            taskName = config.tasks.keySet().iterator().next();
        } else {
            taskName = "clearlag";
        }

        XConfig.TaskConfig taskConfig = config.tasks.get(taskName);
        if (taskConfig == null) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "invalid-task", "%task%", taskName));
            return;
        }

        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "preview-start", "%task%", taskName));

        plugin.getClearExecutor().preview(taskName, taskConfig, (result) -> {
            if (sender instanceof Player && !((Player) sender).isOnline()) {
                return;
            }
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "preview-header", "%task%", result.taskName));
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "preview-summary",
                    "%total%", String.valueOf(result.total),
                    "%items%", String.valueOf(result.items),
                    "%other%", String.valueOf(result.otherEntities)));

            if (result.countsByType.isEmpty()) {
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "preview-empty"));
                return;
            }

            int shown = 0;
            for (Map.Entry<String, Integer> entry : result.countsByType.entrySet()) {
                if (shown >= 8) break;
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "preview-entry",
                        "%type%", entry.getKey(),
                        "%count%", String.valueOf(entry.getValue())));
                shown++;
            }
        });
    }

    private void applyCooldown(CommandSender sender, int cooldownSeconds) {
        if (sender instanceof Player && cooldownSeconds > 0) {
            Player player = (Player) sender;
            if (!player.hasPermission("xclearlag.admin.bypasscooldown")) {
                cooldownManager.setSeconds(player.getUniqueId(), MANUAL_CLEAR_COOLDOWN_KEY, cooldownSeconds);
            }
        }
    }

    private void handleLag(CommandSender sender) {
        if (!sender.hasPermission("xclearlag.admin.lag")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        double tps = plugin.getTpsMonitor().getTPS();
        String tpsColor = tps >= 18 ? "&a" : (tps >= 15 ? "&e" : "&c");

        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "lag-header"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "lag-tps",
                "%color%", tpsColor,
                "%tps%", String.format(Locale.ROOT, "%.2f", tps)));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "lag-memory",
                "%used%", String.valueOf(getUsedMemory()),
                "%max%", String.valueOf(getMaxMemory())));
    }

    private void handleStats(CommandSender sender) {
        if (!sender.hasPermission("xclearlag.admin.stats")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        Metrics metrics = plugin.getMetricsTracker();
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "stats-header"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "stats-total", "%count%", String.valueOf(metrics.getTotalRemoved())));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "stats-average", "%avg%", String.format(Locale.ROOT, "%.1f", metrics.getAverageRemoved())));

        List<Metrics.CleanupRecord> history = metrics.getHistory();
        if (history.isEmpty()) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "stats-no-data"));
        } else {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "stats-history-header"));
            for (int i = 0; i < Math.min(5, history.size()); i++) {
                Metrics.CleanupRecord r = history.get(i);
                String time = df.format(new Date(r.timestamp));
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "stats-history-entry",
                        "%time%", time,
                        "%task%", r.taskName,
                        "%count%", String.valueOf(r.removed),
                        "%tps%", String.format(Locale.ROOT, "%.1f", r.tpsAtTime)));
            }
        }
    }

    private void handleTps(CommandSender sender) {
        if (!sender.hasPermission("xclearlag.admin.lag")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }
        double tps = plugin.getTpsMonitor().getTPS();
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "tps-format",
                "%tps%", String.format(Locale.ROOT, "%.2f", tps)));
    }

    private void sendHelp(CommandSender sender) {
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-header"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-help"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-clear"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-preview"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-lag"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-stats"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-inspect"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-clearchunk"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-tpchunk"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-update"));
        TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "help-reload"));
    }

    private void handleInspect(CommandSender sender, String[] args) {
        if (!sender.hasPermission("xclearlag.admin.inspect")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        Chunk chunk = getTargetChunk(sender, args, 1);
        if (chunk == null) return;

        Location regionLoc = new Location(chunk.getWorld(), (chunk.getX() << 4) + 8.0, 64.0, (chunk.getZ() << 4) + 8.0);
        SchedulerUtil.runRegion(plugin, regionLoc, () -> {
            int items = 0;
            int mobs = 0;
            int total = 0;

            for (Entity entity : chunk.getEntities()) {
                total++;
                if (entity instanceof Item) items++;
                else if (entity instanceof LivingEntity && !(entity instanceof Player)) mobs++;
            }

            final int finalItems = items;
            final int finalMobs = mobs;
            final int finalTotal = total;
            sendReply(sender, () -> TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "inspect-format",
                    "%world%", chunk.getWorld().getName(),
                    "%x%", String.valueOf(chunk.getX()),
                    "%z%", String.valueOf(chunk.getZ()),
                    "%items%", String.valueOf(finalItems),
                    "%mobs%", String.valueOf(finalMobs),
                    "%total%", String.valueOf(finalTotal))));
        });
    }

    private void handleClearChunk(CommandSender sender, String[] args) {
        if (!sender.hasPermission("xclearlag.admin.clearchunk")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        Chunk chunk = getTargetChunk(sender, args, 1);
        if (chunk == null) return;

        ClearTask primaryTask = plugin.getTaskManager().getTaskMap().get("clearlag");
        XConfig.TaskConfig taskCfg = primaryTask != null ? primaryTask.getConfig() : null;
        boolean needPlayers = taskCfg != null && taskCfg.protectNearPlayer;

        plugin.getClearExecutor().preparePlayerSnapshots(needPlayers, (playersByWorld) -> {
            Location regionLoc = new Location(chunk.getWorld(), (chunk.getX() << 4) + 8.0, 64.0, (chunk.getZ() << 4) + 8.0);
            SchedulerUtil.runRegion(plugin, regionLoc, () -> {
                int count = 0;
                for (Entity entity : chunk.getEntities()) {
                    if (entity == null || !entity.isValid() || entity instanceof Player) {
                        continue;
                    }
                    if (taskCfg != null) {
                        if (!plugin.getClearExecutor().shouldRemove(entity, taskCfg, playersByWorld)) {
                            continue;
                        }
                    } else {
                        if (DEFAULT_PROTECTED_CHUNK_TYPES.contains(entity.getType())) continue;
                        if (entity.getCustomName() != null) continue;
                        if (entity instanceof LivingEntity && ((LivingEntity) entity).isLeashed()) continue;
                        if (!(entity instanceof Item) && !(entity instanceof LivingEntity)) continue;
                    }

                    entity.remove();
                    count++;
                }

                final int removed = count;
                sendReply(sender, () -> TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "clearchunk-success",
                        "%count%", String.valueOf(removed),
                        "%x%", String.valueOf(chunk.getX()),
                        "%z%", String.valueOf(chunk.getZ()))));
            });
        });
    }

    private void sendReply(CommandSender sender, Runnable action) {
        if (sender instanceof Player) {
            Player player = (Player) sender;
            SchedulerUtil.runForPlayer(plugin, player, () -> {
                if (player.isOnline()) {
                    action.run();
                }
            });
        } else {
            SchedulerUtil.runTask(plugin, action);
        }
    }

    private void handleTpChunk(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "player-only"));
            return;
        }

        if (!sender.hasPermission("xclearlag.admin.tpchunk")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }

        Player player = (Player) sender;
        Chunk chunk = getTargetChunk(sender, args, 1);
        if (chunk == null) return;

        int x = (chunk.getX() << 4) + 8;
        int z = (chunk.getZ() << 4) + 8;
        int y = chunk.getWorld().getHighestBlockYAt(x, z);
        Location target = new Location(chunk.getWorld(), x + 0.5, y + 1, z + 0.5);

        String successMsg = plugin.getLanguageManager().getWithContext(sender, "tpchunk-success",
                "%x%", String.valueOf(chunk.getX()),
                "%z%", String.valueOf(chunk.getZ()));
        SchedulerUtil.teleport(plugin, player, target, () -> {
            if (player.isOnline()) {
                TextUtil.sendMessage(player, successMsg);
            }
        });
    }

    private void handleUpdate(CommandSender sender) {
        if (!sender.hasPermission("xclearlag.admin.update")) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "no-permission"));
            return;
        }
        if (plugin.getUpdateChecker() == null) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "update-error"));
            return;
        }
        plugin.getUpdateChecker().checkForUpdates(sender);
    }

    private Chunk getTargetChunk(CommandSender sender, String[] args, int startIndex) {
        World world;
        int cx, cz;

        if (args.length <= startIndex) {
            if (!(sender instanceof Player)) {
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "player-only"));
                return null;
            }
            Player p = (Player) sender;
            return p.getLocation().getChunk();
        }

        try {
            if (args.length >= startIndex + 3) {
                world = Bukkit.getWorld(args[startIndex]);
                if (world == null) {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "invalid-world", "%world%", args[startIndex]));
                    return null;
                }
                cx = Integer.parseInt(args[startIndex + 1]);
                cz = Integer.parseInt(args[startIndex + 2]);
            } else if (args.length >= startIndex + 2) {
                if (!(sender instanceof Player)) {
                    TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "player-only"));
                    return null;
                }
                world = ((Player) sender).getWorld();
                cx = Integer.parseInt(args[startIndex]);
                cz = Integer.parseInt(args[startIndex + 1]);
            } else {
                TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "command-usage"));
                return null;
            }
            return world.getChunkAt(cx, cz);
        } catch (NumberFormatException e) {
            TextUtil.sendMessage(sender, plugin.getLanguageManager().getWithContext(sender, "invalid-coordinates"));
            return null;
        }
    }

    private long getUsedMemory() {
        return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024 / 1024;
    }

    private long getMaxMemory() {
        return Runtime.getRuntime().maxMemory() / 1024 / 1024;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filter(Arrays.asList("help", "reload", "clear", "preview", "lag", "tps", "stats", "inspect", "clearchunk", "tpchunk", "update", "debug", "forcemessages"), args[0]);
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("clear")) {
                return filter(new ArrayList<>(plugin.getTaskManager().getTaskMap().keySet()), args[1]);
            }
            if (args[0].equalsIgnoreCase("preview")) {
                return filter(new ArrayList<>(plugin.getConfigManager().get().tasks.keySet()), args[1]);
            }
            if (args[0].equalsIgnoreCase("inspect") || args[0].equalsIgnoreCase("clearchunk") || args[0].equalsIgnoreCase("tpchunk")) {
                List<String> worlds = new ArrayList<>();
                for (World w : Bukkit.getWorlds()) worlds.add(w.getName());
                return filter(worlds, args[1]);
            }
            if (args[0].equalsIgnoreCase("forcemessages")) {
                return filter(Arrays.asList("new", "keep"), args[1]);
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("forcemessages")) {
            List<String> langOptions = new ArrayList<>(plugin.getLanguageManager().getAvailableLanguages());
            langOptions.add("all");
            return filter(langOptions, args[2]);
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> list, String arg) {
        List<String> result = new ArrayList<>();
        for (String s : list) {
            if (s.toLowerCase(Locale.ROOT).startsWith(arg.toLowerCase(Locale.ROOT))) result.add(s);
        }
        return result;
    }
}
