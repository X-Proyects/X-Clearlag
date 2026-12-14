package com.fabian.xclearlag.managers;

import com.fabian.xapi.XAPI;
import com.fabian.xclearlag.XClearlag;
import com.fabian.xclearlag.utils.DebugLogger;

import java.util.UUID;

/**
 * Manages the plugin configuration file via X-API's ConfigManager and exposes the typed XConfig POJO.
 */
public class ConfigManager {

    private final XClearlag plugin;
    private com.fabian.xapi.config.ConfigManager xapiConfigManager;
    private XConfig config;
    public UUID debugPlayer;

    public ConfigManager(XClearlag plugin) {
        this.plugin = plugin;
    }

    public void load() {
        DebugLogger.debug("Config", "Loading configuration via X-API ConfigManager...");
        if (this.xapiConfigManager == null) {
            this.xapiConfigManager = XAPI.createConfigManager(plugin, "code");
        } else {
            this.xapiConfigManager.reload();
        }
        this.config = new XConfig(xapiConfigManager.getConfig());
        DebugLogger.setDebug(this.config.general.debug);
        DebugLogger.debug("Config", "Configuration loaded. Debug=" + this.config.general.debug
                + ", Tasks=" + this.config.tasks.size()
                + ", DisabledWorlds=" + this.config.general.disabledWorlds);
    }

    public void setDebug(boolean enabled) {
        if (this.xapiConfigManager != null) {
            this.xapiConfigManager.setValuePreservingComments("debug", enabled);
            this.config = new XConfig(xapiConfigManager.getConfig());
            DebugLogger.setDebug(enabled);
        }
    }

    public void setDebugPlayer(UUID playerId) {
        this.debugPlayer = playerId;
        DebugLogger.setDebugPlayer(playerId);
    }

    public XConfig get() {
        return config;
    }
}