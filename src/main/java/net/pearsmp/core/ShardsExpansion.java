package net.pearsmp.core;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Exposes PearCore's shard balance to PlaceholderAPI.
 *
 * Placeholders:
 *   %pearcore_shards%             -> 1234
 *   %pearcore_shards_formatted%   -> 1,234
 *
 * This class must stay in the net.pearsmp.core package: it reads
 * PearCore.shops and Shops.balance(Player), both package-private.
 */
public final class ShardsExpansion extends PlaceholderExpansion {

    private final PearCore core;

    public ShardsExpansion(PearCore core) {
        this.core = core;
    }

    @Override
    public String getIdentifier() {
        return "pearcore";
    }

    @Override
    public String getAuthor() {
        return "PearSMP";
    }

    @Override
    public String getVersion() {
        return core.getDescription().getVersion();
    }

    /** Keep the hook alive across /papi reload. */
    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null || params == null) {
            return "";
        }

        // Shops.balance() needs an online Player. Offline players read as 0
        // rather than null, so scoreboard lines keep their label instead of
        // vanishing (TAB hides any line whose placeholder returns empty).
        Player online = player.getPlayer();
        if (online == null) {
            return "0";
        }

        int shards;
        try {
            shards = core.shops.balance(online);
        } catch (Exception ex) {
            core.getLogger().warning("Shard placeholder failed: " + ex.getMessage());
            return "0";
        }

        if (params.equalsIgnoreCase("shards")) {
            return String.valueOf(shards);
        }
        if (params.equalsIgnoreCase("shards_formatted")) {
            return NumberFormat.getIntegerInstance(Locale.US).format(shards);
        }

        // Unknown placeholder: returning null tells PlaceholderAPI this
        // expansion does not handle it, instead of silently showing a number.
        return null;
    }
}
