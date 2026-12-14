package com.fabian.xclearlag.managers;

import com.fabian.xclearlag.utils.DebugLogger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages the countdown state for a task.
 */
public class CountdownManager {

    private final int interval;
    private final List<Integer> warningSeconds;
    private final int maxWarningSeconds;
    private int currentSeconds;

    public CountdownManager(int interval, List<Integer> warningSeconds) {
        this.interval = Math.max(1, interval);
        this.warningSeconds = warningSeconds != null ? new ArrayList<>(warningSeconds) : new ArrayList<>();
        int maxWarn = 0;
        for (Integer w : this.warningSeconds) {
            if (w != null && w > maxWarn && w <= this.interval) {
                maxWarn = w;
            }
        }
        this.maxWarningSeconds = maxWarn;
        this.currentSeconds = this.interval;
        DebugLogger.debug("Countdown", "Created: interval=" + this.interval + "s, warnings=" + this.warningSeconds);
    }

    /**
     * Decrements the counter.
     * @return Seconds left.
     */
    public int decrement() {
        if (currentSeconds > 0) {
            currentSeconds--;
        }
        return currentSeconds;
    }

    public void reset() {
        this.currentSeconds = interval;
        DebugLogger.debug("Countdown", "Reset to " + interval + "s.");
    }

    /**
     * Jumps the countdown to immediately before the highest configured warning second
     * (used when manual-clear.instant is false).
     *
     * @return true if a warning window exists and the countdown was armed, false if it should run immediately.
     */
    public boolean jumpToWarningWindow() {
        if (maxWarningSeconds <= 0) {
            return false;
        }
        this.currentSeconds = maxWarningSeconds + 1;
        return true;
    }

    public int getCurrentSeconds() {
        return currentSeconds;
    }

    public int getMaxWarningSeconds() {
        return maxWarningSeconds;
    }

    public List<Integer> getWarningSeconds() {
        return Collections.unmodifiableList(warningSeconds);
    }

    public boolean isWarning(int seconds) {
        return warningSeconds.contains(seconds);
    }
}
