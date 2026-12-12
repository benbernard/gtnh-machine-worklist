package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import java.io.File;
import java.lang.reflect.Field;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import cpw.mods.fml.relauncher.FMLInjectionData;

public class ClientConfigTest {

    @Rule
    public TemporaryFolder directory = new TemporaryFolder();

    @Test
    public void hidesByDefaultAndSavesLiveChanges() throws Exception {
        // Forge uses the game directory for relative config paths even outside the game.
        Field home = FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        Object original = home.get(null);
        try {
            home.set(null, directory.getRoot());
            File file = new File(directory.getRoot(), "machineworklist.cfg");
            ClientConfig.load(file);
            assertTrue(file.isFile());
            assertEquals(0, ClientConfig.renderedBonus(1));
            ClientConfig.general()
                .get("showBonusAspectSparkle")
                .set(true);
            ClientConfig.sync();
            assertEquals(0, ClientConfig.renderedBonus(0));
            assertEquals(3, ClientConfig.renderedBonus(3));
            ClientConfig.load(file);
            assertEquals(1, ClientConfig.renderedBonus(1));
            ClientConfig.general()
                .get("showBonusAspectSparkle")
                .set(false);
            ClientConfig.sync();
            assertEquals(0, ClientConfig.renderedBonus(1));
        } finally {
            home.set(null, original);
        }
    }
}
