package com.fabian.xclearlag.commands;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.utils.PlayerUtil;
import com.fabian.xapi.utils.SoundUtil;
import com.fabian.xclearlag.XClearlag;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Dispatches commands with special handling for X-Clearlag bracket tags.
 * Uses X-API's PlayerUtil, TextUtil, SoundUtil, and SchedulerUtil for full 1.8.8-26.3+ and Folia compatibility.
 */
public class CommandDispatcher {

    private final XClearlag plugin;

    public CommandDispatcher(XClearlag plugin) {
        this.plugin = plugin;
    }

    public void dispatch(String cmd, Collection<? extends Player> players, int secondsLeft) {
        if (cmd == null || cmd.trim().isEmpty()) return;
        cmd = cmd.trim();
        DebugLogger.debug("CommandDispatch", "Dispatching: " + cmd);

        if (handleSpecialCommand(cmd, players, secondsLeft)) return;

        final String processedCmd = processPlaceholders(null, cmd, secondsLeft);
        SchedulerUtil.runTask(plugin, () -> {
            try {
                Bukkit.dispatchCommand(new SilentCommandSender(), processedCmd);
            } catch (Exception e) {
                plugin.logWarning("Error executing command: " + processedCmd);
            }
        });
    }

    public void dispatch(List<String> cmds, Collection<? extends Player> players, int secondsLeft) {
        if (cmds == null || cmds.isEmpty()) return;
        DebugLogger.debug("CommandDispatch", "Dispatching " + cmds.size() + " commands.");

        String pendingTitle = null;
        String pendingSubtitle = null;

        for (String raw : cmds) {
            if (raw == null || raw.trim().isEmpty()) continue;
            String cmd = raw.trim();
            String upper = cmd.toUpperCase(Locale.ROOT);

            if (upper.startsWith("[TITLE]")) {
                if (pendingTitle != null || pendingSubtitle != null) {
                    sendPairedTitle(players, pendingTitle, pendingSubtitle, secondsLeft);
                    pendingSubtitle = null;
                }
                pendingTitle = cmd.substring(7).trim();
                continue;
            }
            if (upper.startsWith("[SUBTITLE]")) {
                pendingSubtitle = cmd.substring(10).trim();
                continue;
            }

            if (pendingTitle != null || pendingSubtitle != null) {
                sendPairedTitle(players, pendingTitle, pendingSubtitle, secondsLeft);
                pendingTitle = null;
                pendingSubtitle = null;
            }
            dispatch(cmd, players, secondsLeft);
        }

        if (pendingTitle != null || pendingSubtitle != null) {
            sendPairedTitle(players, pendingTitle, pendingSubtitle, secondsLeft);
        }
    }

    private void sendPairedTitle(Collection<? extends Player> players, String titleTemplate, String subtitleTemplate, int secondsLeft) {
        String title = titleTemplate != null ? titleTemplate.replace("%time%", String.valueOf(secondsLeft)) : "";
        String subtitle = subtitleTemplate != null ? subtitleTemplate.replace("%time%", String.valueOf(secondsLeft)) : "";
        for (Player p : players) {
            if (p == null || !p.isOnline()) continue;
            SchedulerUtil.runForPlayer(plugin, p, () -> {
                if (p.isOnline()) {
                    PlayerUtil.sendTitle(p, title, subtitle, 10, 40, 10);
                }
            });
        }
    }

    private boolean handleSpecialCommand(String cmd, Collection<? extends Player> players, int secondsLeft) {
        String upper = cmd.toUpperCase(Locale.ROOT);

        if (upper.startsWith("[TITLE]")) {
            DebugLogger.debug("CommandDispatch", "Special command: [TITLE] for " + players.size() + " players");
            String title = cmd.substring(7).trim().replace("%time%", String.valueOf(secondsLeft));
            for (Player p : players) {
                if (p == null || !p.isOnline()) continue;
                SchedulerUtil.runForPlayer(plugin, p, () -> {
                    if (p.isOnline()) {
                        PlayerUtil.sendTitle(p, title, "", 10, 40, 10);
                    }
                });
            }
            return true;
        }

        if (upper.startsWith("[SUBTITLE]")) {
            String subtitle = cmd.substring(10).trim().replace("%time%", String.valueOf(secondsLeft));
            for (Player p : players) {
                if (p == null || !p.isOnline()) continue;
                SchedulerUtil.runForPlayer(plugin, p, () -> {
                    if (p.isOnline()) {
                        PlayerUtil.sendTitle(p, "", subtitle, 10, 40, 10);
                    }
                });
            }
            return true;
        }

        if (upper.startsWith("[ACTIONBAR]")) {
            String actionBar = cmd.substring(11).trim().replace("%time%", String.valueOf(secondsLeft));
            for (Player p : players) {
                if (p == null || !p.isOnline()) continue;
                SchedulerUtil.runForPlayer(plugin, p, () -> {
                    if (p.isOnline()) {
                        TextUtil.sendActionBar(p, actionBar);
                    }
                });
            }
            return true;
        }

        if (upper.startsWith("[BROADCAST]")) {
            String msg = cmd.substring(11).trim().replace("%time%", String.valueOf(secondsLeft));
            TextUtil.broadcast(msg);
            return true;
        }

        if (upper.startsWith("[MESSAGE]")) {
            String msg = cmd.substring(9).trim().replace("%time%", String.valueOf(secondsLeft));
            for (Player p : players) {
                if (p == null || !p.isOnline()) continue;
                SchedulerUtil.runForPlayer(plugin, p, () -> {
                    if (p.isOnline()) {
                        TextUtil.sendMessage(p, msg);
                    }
                });
            }
            return true;
        }

        if (upper.startsWith("[SOUND]")) {
            String soundName = cmd.substring(7).trim();
            for (Player p : players) {
                if (p == null || !p.isOnline()) continue;
                SchedulerUtil.runForPlayer(plugin, p, () -> {
                    if (p.isOnline()) {
                        SoundUtil.play(p, soundName, 1.0f, 1.0f);
                    }
                });
            }
            return true;
        }

        return false;
    }

    private String processPlaceholders(Player player, String text, int secondsLeft) {
        String processed = text.replace("%time%", String.valueOf(secondsLeft));
        if (player != null) {
            processed = TextUtil.applyPapi(player, processed);
        }
        return TextUtil.translateColors(processed);
    }
}
