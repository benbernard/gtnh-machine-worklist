package com.benbernard.machineworklist;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mod(
    modid = "machineworklist",
    name = "GTNH Machine Worklist",
    guiFactory = "com.benbernard.machineworklist.WorklistGuiFactory",
    version = Tags.VERSION,
    dependencies = "required-after:NotEnoughItems@[2.8.44-GTNH]",
    acceptableRemoteVersions = "*")
public class MachineWorklist {

    @SidedProxy(
        clientSide = "com.benbernard.machineworklist.ClientProxy",
        serverSide = "com.benbernard.machineworklist.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (event.getSide()
            .isClient()) ClientConfig.load(event.getSuggestedConfigurationFile());
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init();
    }
}
