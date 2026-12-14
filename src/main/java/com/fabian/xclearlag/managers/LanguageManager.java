package com.fabian.xclearlag.managers;

import com.fabian.xapi.XAPI;
import com.fabian.xclearlag.XClearlag;
import com.fabian.xclearlag.utils.DebugLogger;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Map;

/**
 * Manages localized messages by delegating to X-API's LanguageManager.
 */
public class LanguageManager {

    private static final String[] DEFAULT_LANGUAGES = {"en", "es", "pt", "ja", "ru", "custom"};

    private final XClearlag plugin;
    private com.fabian.xapi.language.LanguageManager xapiLanguageManager;

    public LanguageManager(XClearlag plugin) {
        this.plugin = plugin;
    }

    public void load() {
        DebugLogger.debug("Messages", "Loading messages via X-API LanguageManager...");
        XConfig config = plugin.getConfigManager().get();
        String lang = (config != null) ? config.general.language : plugin.getConfig().getString("language", "en");
        String prefix = (config != null) ? config.general.prefix : plugin.getConfig().getString("prefix", "&8[&bX-ClearLag&8] &7");

        if (this.xapiLanguageManager == null) {
            this.xapiLanguageManager = XAPI.createLanguageManager(plugin, lang, prefix, false, DEFAULT_LANGUAGES);
        } else {
            this.xapiLanguageManager.reload(lang, prefix);
        }
        DebugLogger.debug("Messages", "Active language loaded: " + getActiveLanguage());
    }

    public String getWithContext(CommandSender sender, String key, String... replacements) {
        if (xapiLanguageManager == null) return "";
        String raw = xapiLanguageManager.getRawMessage(key);
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        Map<String, String> placeholders = com.fabian.xapi.language.LanguageManager.placeholders((Object[]) replacements);
        return xapiLanguageManager.getColoredMessage(sender, key, placeholders);
    }

    public String get(String key, String... replacements) {
        return getWithContext(null, key, replacements);
    }

    public List<String> getAvailableLanguages() {
        return xapiLanguageManager.getAvailableLanguages();
    }

    public String getActiveLanguage() {
        return xapiLanguageManager.getCurrentLanguage();
    }

    public boolean forceReloadMessages(String langCode) {
        return xapiLanguageManager.forceKeep(langCode);
    }

    public int forceReloadAllMessages() {
        return xapiLanguageManager.forceKeep();
    }

    public boolean forceResetMessages(String langCode) {
        return xapiLanguageManager.forceNew(langCode);
    }

    public int forceResetAllMessages() {
        return xapiLanguageManager.forceNew();
    }
}
