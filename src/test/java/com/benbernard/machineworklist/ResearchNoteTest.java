package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.Test;

public class ResearchNoteTest {

    @Test
    public void sparseGridKeepsVoidCoordinatesAndDetachedPlacements() {
        NBTTagCompound note = new NBTTagCompound();
        assertNull(ResearchNote.decode(note));
        NBTTagList grid = new NBTTagList();
        note.setTag("hexgrid", grid);
        grid.appendTag(cell(-1, -2, 1, "aer"));
        grid.appendTag(cell(-1, -1, 2, "lux"));
        grid.appendTag(cell(1, 0, 0, ""));
        ResearchNote first = ResearchNote.decode(note);
        assertEquals(3, first.radius);
        assertEquals(3, first.cells.size());
        assertTrue(first.cells.get(0).fixed);
        assertFalse(first.cells.get(1).fixed);
        assertTrue(
            first.cells.stream()
                .noneMatch(hex -> hex.q == 0 && hex.r == 0));
        grid.getCompoundTagAt(1)
            .setString("aspect", "ignis");
        assertEquals("lux", first.cells.get(1).aspect);
        assertEquals("ignis", ResearchNote.decode(note).cells.get(1).aspect);
        assertNull(ResearchNote.decode(null));
    }

    private static NBTTagCompound cell(int q, int r, int type, String aspect) {
        NBTTagCompound cell = new NBTTagCompound();
        cell.setByte("hexq", (byte) q);
        cell.setByte("hexr", (byte) r);
        cell.setByte("type", (byte) type);
        cell.setString("aspect", aspect);
        return cell;
    }
}
