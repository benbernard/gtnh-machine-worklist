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

    @Test
    public void fluidCellSizeIsOneOfGregTechsLargeCellsAndDefaultsToAluminium() throws Exception {
        Field home = FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        Object original = home.get(null);
        try {
            home.set(null, directory.getRoot());
            File file = new File(directory.getRoot(), "machineworklist.cfg");
            ClientConfig.load(file);
            assertEquals(32000, FluidCells.cell().litres);
            assertEquals("Large Aluminium Fluid Cell", FluidCells.cell().name);
            assertEquals("32 kL", FluidCells.label());
            ClientConfig.general()
                .get("fluidCellLitres")
                .set("8000");
            ClientConfig.sync();
            assertEquals(8000, FluidCells.cell().litres);
            assertEquals("Large Steel Fluid Cell", FluidCells.cell().name);
            assertEquals("9 x 8 kL + 4,000 L", FluidCells.text(76000));
            assertEquals("28% of 8 kL", FluidCells.text(2304));
            // The saved choice survives a restart.
            ClientConfig.load(file);
            assertEquals(8000, FluidCells.cell().litres);
            // A size no cell has is replaced in the file by the default, not kept as a silent mismatch.
            ClientConfig.general()
                .get("fluidCellLitres")
                .set("12345");
            ClientConfig.sync();
            assertEquals(32000, FluidCells.cell().litres);
            assertEquals(
                "32000",
                ClientConfig.general()
                    .get("fluidCellLitres")
                    .getString());
            ClientConfig.general()
                .get("fluidCellLitres")
                .set("131,072,000");
            ClientConfig.sync();
            assertEquals(131072000, FluidCells.cell().litres);
            assertEquals("131,072 kL", FluidCells.label());
            assertEquals(32000, FluidCells.choose("many"));
        } finally {
            FluidCells.choose("32000");
            home.set(null, original);
        }
    }

    @Test
    public void fluidTotalsAreWholeCellsPlusLitresAndASmallAmountIsAShareNeverRoundedUp() throws Exception {
        assertEquals("", FluidCells.text(0, 32000, "32 kL"));
        assertEquals("under 0.01% of 32 kL", FluidCells.text(3, 32000, "32 kL"));
        assertEquals("0.01% of 32 kL", FluidCells.text(4, 32000, "32 kL"));
        assertEquals("0.1% of 32 kL", FluidCells.text(32, 32000, "32 kL"));
        assertEquals("0.11% of 32 kL", FluidCells.text(36, 32000, "32 kL"));
        assertEquals("1% of 32 kL", FluidCells.text(320, 32000, "32 kL"));
        assertEquals("7.2% of 32 kL", FluidCells.text(2304, 32000, "32 kL"));
        assertEquals("12% of 32 kL", FluidCells.text(4000, 32000, "32 kL"));
        assertEquals("99% of 32 kL", FluidCells.text(31999, 32000, "32 kL"));
        assertEquals("1 x 32 kL", FluidCells.text(32000, 32000, "32 kL"));
        assertEquals("2 x 32 kL + 12,000 L", FluidCells.text(76000, 32000, "32 kL"));
        assertEquals("3 x 32 kL + 12,000 L", FluidCells.text(108000, 32000, "32 kL"));
        assertEquals("288,230,376,151,711 x 32 kL + 23,807 L", FluidCells.text(Long.MAX_VALUE, 32000, "32 kL"));
        assertEquals(9, FluidCells.SIZES.length);
        assertEquals(FluidCells.SIZES.length, FluidCells.FIELDS.length);
        assertEquals(FluidCells.SIZES.length, FluidCells.NAMES.length);
        assertArrayEquals(
            new String[] { "8000", "32000", "64000", "128000", "512000", "2048000", "8192000", "32768000",
                "131072000" },
            FluidCells.choices());
    }
}
