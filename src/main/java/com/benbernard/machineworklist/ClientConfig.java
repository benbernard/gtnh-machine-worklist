package com.benbernard.machineworklist;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

public final class ClientConfig {

    private static Configuration config;
    private static boolean showBonusAspectSparkle;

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
        if (config.hasChanged()) config.save();
    }

    static net.minecraftforge.common.config.ConfigCategory general() {
        return config.getCategory(Configuration.CATEGORY_GENERAL);
    }

    /** Called by the transformed palette on the client thread. Never changes the stored points. */
    public static int renderedBonus(int bonus) {
        return showBonusAspectSparkle ? bonus : 0;
    }
}
