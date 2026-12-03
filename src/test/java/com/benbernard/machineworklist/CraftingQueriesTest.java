package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import org.junit.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class CraftingQueriesTest {

    private boolean known(String channel, ByteBuf bytes) {
        return CraftingQueries.readOnly(channel, bytes, "1.10.3-GTNH", "2.5.10-GTNH", "1.4.24-GTNH", 24);
    }

    @Test
    public void onlyAuditedQueryShapesAndVersionsCanPreserveABaseline() {
        ByteBuf mob = Unpooled.buffer()
            .writeByte(0)
            .writeByte(0)
            .writeShort(0)
            .writeInt(17);
        assertTrue(known("AS_IF", mob));
        mob.setByte(0, 1);
        assertFalse(known("AS_IF", mob));
        mob.setByte(0, 0)
            .setShort(2, 2);
        assertFalse(known("AS_IF", mob));
        ByteBuf bag = Unpooled.buffer()
            .writeByte(12)
            .writeByte(36)
            .writeZero(40);
        assertTrue(known("Backpack", bag));
        bag.setByte(0, 2); // GUI commands can mutate inventory
        assertFalse(known("Backpack", bag));
        bag.setByte(0, 12);
        assertFalse(CraftingQueries.readOnly("Backpack", bag, "", "2.5.11-GTNH", "", -1));
        ByteBuf logistics = Unpooled.buffer()
            .writeShort(24)
            .writeInt(0);
        assertTrue(known("LogisticsPipes", logistics));
        assertFalse(CraftingQueries.readOnly("LogisticsPipes", logistics, "", "", "1.4.24-GTNH", -1));
        logistics.setShort(0, 25);
        assertFalse(known("LogisticsPipes", logistics));
        assertFalse(known("unrecognized", bag));
        assertEquals(0, bag.readerIndex());
        assertEquals(0, mob.readerIndex());
        assertEquals(0, logistics.readerIndex());
        mob.release();
        bag.release();
        logistics.release();
    }
}
