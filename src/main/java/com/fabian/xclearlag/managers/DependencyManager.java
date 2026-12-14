package com.fabian.xclearlag.managers;

import com.fabian.xapi.XAPI;
import com.fabian.xclearlag.XClearlag;
import com.fabian.xclearlag.utils.DebugLogger;

public class DependencyManager {

    private final XClearlag plugin;

    public DependencyManager(XClearlag plugin) {
        this.plugin = plugin;
    }

    public void loadDependencies() {
        try {
            plugin.getLogger().info("Loading runtime dependencies via X-API...");
            DebugLogger.debug("Dependency", "Loading Adventure dependencies...");
            XAPI.loadAdventureLibraries();
            plugin.getLogger().info("All dependencies loaded successfully!");
            DebugLogger.debug("Dependency", "All dependencies loaded.");
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to load runtime dependencies! " + e.getMessage());
            DebugLogger.debug("Dependency", "Failed to load dependencies!", e);
        }
    }
}
