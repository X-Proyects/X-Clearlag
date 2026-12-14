package com.fabian.xclearlag.managers;

import com.fabian.xapi.utils.BossBarUtil;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Manages the countdown BossBar display via X-API's multi-version BossBarUtil
 * (supporting 1.9+ BossBar and 1.8.8 ActionBar fallback) while preventing
 * multiple concurrent tasks from overwriting each other's countdown bar.
 */
public class BossBarManager {

    private final ConfigManager configManager;
    private volatile String activeTaskName;

    public BossBarManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public void update(String taskName, int secondsLeft, int totalSeconds, int maxWarningSeconds) {
        XConfig config = configManager.get();
        if (!config.general.bossBarEnabled) {
            hide();
            return;
        }

        String effectiveTaskName = (taskName != null && !taskName.isEmpty()) ? taskName : "_default";

        // Only display the BossBar during the configured warning window (or <= 60s)
        int displayWindow = maxWarningSeconds > 0 ? maxWarningSeconds : Math.min(totalSeconds, 60);
        if (secondsLeft <= 0 || secondsLeft > displayWindow) {
            if (effectiveTaskName.equalsIgnoreCase(activeTaskName)) {
                hide();
            }
            return;
        }

        // Prevent a second concurrent task from hijacking an already active countdown bar
        if (activeTaskName != null && !activeTaskName.equalsIgnoreCase(effectiveTaskName)) {
            return;
        }
        activeTaskName = effectiveTaskName;

        double progress = (displayWindow > 0) ? (double) secondsLeft / displayWindow : 0.0;
        progress = Math.max(0.0, Math.min(1.0, progress));

        String title = config.general.bossBarTitle.replace("%time%", String.valueOf(secondsLeft));
        String color = config.general.bossBarColor;
        String style = config.general.bossBarStyle;

        for (Player player : Bukkit.getOnlinePlayers()) {
            BossBarUtil.show(player, title, progress, color, style);
        }
    }

    public void update(int secondsLeft, int totalSeconds) {
        update(null, secondsLeft, totalSeconds, totalSeconds);
    }

    public void hide(String taskName) {
        if (activeTaskName == null) {
            return;
        }
        if (taskName == null || taskName.equalsIgnoreCase(activeTaskName)) {
            hide();
        }
    }

    public void hide() {
        if (activeTaskName == null) {
            return;
        }
        activeTaskName = null;
        BossBarUtil.hideAll();
        DebugLogger.debug("BossBar", "BossBar hidden and removed.");
    }
}
