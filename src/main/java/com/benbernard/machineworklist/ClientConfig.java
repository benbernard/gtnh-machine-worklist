package com.benbernard.machineworklist;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

public final class ClientConfig {

    private static Configuration config;
    private static boolean showBonusAspectSparkle;
    private static boolean syncMinecraftWorlds;

    private ClientConfig() {}

    static void load(File file) {
        config = new Configuration(file);
        sync();
    }

    static void sync() {
        showBonusAspectSparkle = config.getBoolean(
            "showBonusAspectSparkle",
            Configuration.CATEGORY_GENERAL,
            false,
            "Show the animated star on aspects with a bonus point at the Thaumcraft research table.",
            "machineworklist.config.showBonusAspectSparkle");
        syncMinecraftWorlds = config.getBoolean(
            "syncMinecraftWorlds",
            Configuration.CATEGORY_GENERAL,
            false,
            "Sync VisualProspecting discoveries when entering and leaving a world through Prism. Applies on the next Minecraft launch.",
            "machineworklist.config.syncMinecraftWorlds");
        if (config.hasChanged()) config.save();
    }

    static boolean syncMinecraftWorlds() {
        return syncMinecraftWorlds;
    }

    static net.minecraftforge.common.config.ConfigCategory general() {
        return config.getCategory(Configuration.CATEGORY_GENERAL);
    }

    /** Called by the transformed palette on the client thread. Never changes the stored points. */
    public static int renderedBonus(int bonus) {
        return showBonusAspectSparkle ? bonus : 0;
    }
}
