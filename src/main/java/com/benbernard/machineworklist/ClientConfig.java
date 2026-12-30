package com.benbernard.machineworklist;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

public final class ClientConfig {

    private static Configuration config;
    private static boolean showBonusAspectSparkle;
    private static boolean syncMinecraftWorlds;
    static volatile boolean displayLink;
    static boolean machineView = true;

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
        displayLink = config.getBoolean(
            "displayLink",
            Configuration.CATEGORY_GENERAL,
            true,
            "Share tooltips and position with the local Minecraft Sync display when it is running.",
            "machineworklist.config.displayLink");
        machineView = config.getBoolean(
            "machineView",
            Configuration.CATEGORY_GENERAL,
            true,
            "Show a Worklist recipe as its NEI machine picture with total quantities. Press V in the recipe to switch to the text rows.",
            "machineworklist.config.machineView");
        net.minecraftforge.common.config.Property cell = config.get(
            Configuration.CATEGORY_GENERAL,
            "fluidCellLitres",
            String.valueOf(FluidCells.DEFAULT),
            "Fluid cell that amounts are counted in, on the display and in the Worklist, in litres: 8000 (Large Steel), 32000 (Large Aluminium), 64000 (Large Stainless Steel), 128000 (Large Titanium), 512000 (Large Tungstensteel), 2048000 (Large Chrome), 8192000 (Large Iridium), 32768000 (Large Osmium) or 131072000 (Large Neutronium). [default: 32000]");
        cell.setValidValues(FluidCells.choices());
        cell.setLanguageKey("machineworklist.config.fluidCellLitres");
        String size = String.valueOf(FluidCells.choose(cell.getString()));
        // A size with no cell behind it is replaced in the file, so the file says what is in use.
        if (!size.equals(cell.getString())) cell.set(size);
        if (config.hasChanged()) config.save();
    }

    static void setMachineView(boolean enabled) {
        machineView = enabled;
        if (config == null) return;
        general().get("machineView")
            .set(enabled);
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
