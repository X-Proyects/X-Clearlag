package com.fabian.xclearlag.utils;

import org.bukkit.plugin.Plugin;

import java.util.UUID;

/**
 * Facade delegating debug logging to X-API's isolated per-plugin DebugLogger.Context.
 */
public final class DebugLogger {

    private static volatile com.fabian.xapi.utils.DebugLogger.Context context =
            com.fabian.xapi.utils.DebugLogger.forPlugin(null, "X-Clearlag");

    private DebugLogger() {
    }

    public static void init(Plugin plugin) {
        context = com.fabian.xapi.utils.DebugLogger.forPlugin(plugin, "X-Clearlag");
    }

    public static void shutdown(Plugin plugin) {
        com.fabian.xapi.utils.DebugLogger.unregister(plugin);
    }

    public static void setDebug(boolean enabled) {
        context.setDebug(enabled);
    }

    public static void setDebugPlayer(UUID playerId) {
        context.setDebugPlayer(playerId);
    }

    public static UUID getDebugPlayer() {
        return context.getDebugPlayer();
    }

    public static boolean isDebugEnabled() {
        return context.isDebugEnabled();
    }

    public static void debug(String message) {
        context.debug(message);
    }

    public static void debug(String category, String message) {
        context.debug(category, message);
    }

    public static void debug(String category, String message, Throwable throwable) {
        context.debug(category, message, throwable);
    }
}