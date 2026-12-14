package com.fabian.xclearlag.managers;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.logging.Logger;

/**
 * Handles all user-facing notifications (Chat, BossBar, Console).
 * Separates UI concerns from cleanup logic.
 */
public class CleanupNotifier {

    private final LanguageManager languageManager;
    private final BossBarManager bossBarManager;
    @SuppressWarnings("unused")
    private final Logger logger;

    public CleanupNotifier(LanguageManager languageManager, BossBarManager bossBarManager, Logger logger) {
        this.languageManager = languageManager;
        this.bossBarManager = bossBarManager;
        this.logger = logger;
    }

    public void updateCountdown(String taskName, int secondsLeft, int totalSeconds, int maxWarningSeconds) {
        bossBarManager.update(taskName, secondsLeft, totalSeconds, maxWarningSeconds);
    }

    public void updateCountdown(int secondsLeft, int totalSeconds) {
        bossBarManager.update(secondsLeft, totalSeconds);
    }

    public void broadcast(String keyOrRaw, boolean raw, CommandSender context) {
        broadcast(keyOrRaw, raw, context, true);
    }

    public void broadcast(String keyOrRaw, boolean raw, CommandSender context, boolean broadcastToAllPlayers) {
        DebugLogger.debug("Notifier", "Broadcasting: " + keyOrRaw + " (raw=" + raw + ", toAll=" + broadcastToAllPlayers + ")");
        String msgTemplate = raw ? keyOrRaw : languageManager.get(keyOrRaw);
        if (msgTemplate == null || msgTemplate.isEmpty()) return;

        // Send plain text to console to avoid double prefixing
        Bukkit.getConsoleSender().sendMessage(TextUtil.stripColor(TextUtil.translateColors(msgTemplate)));

        if (!broadcastToAllPlayers) {
            if (context instanceof Player && ((Player) context).isOnline()) {
                TextUtil.sendMessage(context, msgTemplate);
            }
            return;
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("xclearlag.notify")) {
                TextUtil.sendMessage(p, msgTemplate);
            }
        }
    }

    public void hideUI(String taskName) {
        bossBarManager.hide(taskName);
    }

    public void hideUI() {
        bossBarManager.hide();
    }
}
