package com.benbernard.machineworklist;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;

/** Narrow exceptions for GTNH background queries; unrecognized versions and messages stay conservative. */
final class CraftingQueries {

    private final String infernal;
    private final String backpack;
    private final String logistics;
    private final int chestClosed;

    CraftingQueries() {
        infernal = version("InfernalMobs");
        backpack = version("Backpack");
        logistics = version("LogisticsPipes");
        chestClosed = chestClosedId(logistics);
    }

    private static String version(String id) {
        try {
            ModContainer mod = Loader.instance()
                .getIndexedModList()
                .get(id);
            return mod == null ? "" : mod.getVersion();
        } catch (RuntimeException unavailable) {
            return "";
        }
    }

    private static int chestClosedId(String version) {
        if (!"1.4.24-GTNH".equals(version)) return -1;
        try {
            // IDs depend on the registered packet list, so do not guess an ordinal.
            Class<?> handler = Class.forName("logisticspipes.network.PacketHandler");
            java.util.List<?> packets = (java.util.List<?>) handler.getField("packetlist")
                .get(null);
            for (Object packet : packets) {
                if (packet.getClass()
                    .getName()
                    .equals("logisticspipes.network.packets.chassis.ChestGuiClosed"))
                    return ((Number) packet.getClass()
                        .getMethod("getId")
                        .invoke(packet)).intValue();
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return -1;
        }
        return -1;
    }

    boolean readOnly(Object message) {
        if (!(message instanceof FMLProxyPacket)) return false;
        FMLProxyPacket packet = (FMLProxyPacket) message;
        return readOnly(packet.channel(), packet.payload(), infernal, backpack, logistics, chestClosed);
    }

    static boolean readOnly(String channel, ByteBuf bytes, String infernal, String backpack, String logistics,
        int chestClosed) {
        int start = bytes.readerIndex();
        int size = bytes.readableBytes();
        // MobModsPacket reads entity modifiers/health and sends display information, without inventory writes.
        if ("AS_IF".equals(channel) && "1.10.3-GTNH".equals(infernal))
            return size >= 8 && bytes.getUnsignedByte(start) == 0
                && bytes.getUnsignedByte(start + 1) == 0
                && size == 8 + 2 * bytes.getUnsignedShort(start + 2);
        // MessagePersonalBackpack only looks up a saved backpack and replies with its display metadata.
        if ("Backpack".equals(channel) && "2.5.10-GTNH".equals(backpack))
            return size == 42 && bytes.getUnsignedByte(start) == 12 && bytes.getUnsignedByte(start + 1) == 36;
        // ChestGuiClosed removes a notification subscriber; it neither closes a container nor moves items.
        return "LogisticsPipes".equals(channel) && "1.4.24-GTNH".equals(logistics)
            && chestClosed >= 0
            && size == 6
            && bytes.getUnsignedShort(start) == chestClosed;
    }
}
