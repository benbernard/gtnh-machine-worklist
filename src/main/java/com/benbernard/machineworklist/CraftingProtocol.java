package com.benbernard.machineworklist;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Fixed-width client requests contain comparisons and clicks, never item stacks to install. */
final class CraftingProtocol {

    static final String CHANNEL = "MWCraft1";
    static final int VERSION = 1;
    static final int HELLO = 1, WINDOW = 2, EXECUTE = 3, RESULT = 4, REPAIR = 5;
    static final int OK = 0, REFUSED = 1, RETIRED = 2;
    static final int MAX_SLOTS = 256, MAX_CLICKS = 896, MAX_BYTES = 128 * 1024;

    static final class Click {

        final int slot, button, mode;
        final byte[] expected;

        Click(int slot, int button, int mode, byte[] expected) {
            this.slot = slot;
            this.button = button;
            this.mode = mode;
            this.expected = expected.clone();
        }

        boolean allowed(int slots) {
            return slot >= 0 && slot < slots
                && (button == 0 || button == 1)
                && (mode == 0 || mode == 1)
                && expected.length == InventoryFingerprint.LENGTH;
        }
    }

    static final class Request {

        long session, token, nonce;
        int window, slots;
        boolean repair;
        byte[] before, after;
        final List<Click> clicks = new ArrayList<>();
    }

    static final class Response {

        long session, token, nonce;
        int window, status, executed;
        ItemStack[] contents;
        ItemStack cursor;
    }

    static PacketBuffer start(int type) {
        PacketBuffer out = new PacketBuffer(Unpooled.buffer());
        out.writeByte(type);
        out.writeInt(VERSION);
        return out;
    }

    static FMLProxyPacket packet(PacketBuffer bytes) {
        if (bytes.readableBytes() > MAX_BYTES) throw new IllegalArgumentException("Crafting packet too large");
        // Forge 1.7 converts the entire backing array to C17/S3F, including spare
        // capacity. A tight copy preserves strict framing on both transports.
        byte[] payload = new byte[bytes.readableBytes()];
        bytes.getBytes(bytes.readerIndex(), payload);
        return new FMLProxyPacket(Unpooled.wrappedBuffer(payload), CHANNEL);
    }

    static PacketBuffer input(ByteBuf bytes) {
        if (bytes.readableBytes() < 5 || bytes.readableBytes() > MAX_BYTES)
            throw new IllegalArgumentException("Invalid crafting packet length");
        return new PacketBuffer(bytes.duplicate());
    }

    static int type(PacketBuffer input) {
        int type = input.readUnsignedByte();
        if (input.readInt() != VERSION) throw new IllegalArgumentException("Unsupported crafting protocol");
        return type;
    }

    static void end(PacketBuffer input) {
        if (input.isReadable()) throw new IllegalArgumentException("Trailing crafting data");
    }

    static PacketBuffer encode(Request request) {
        PacketBuffer out = start(request.repair ? REPAIR : EXECUTE);
        out.writeLong(request.session);
        out.writeLong(request.token);
        out.writeLong(request.nonce);
        out.writeInt(request.window);
        out.writeShort(request.slots);
        if (!request.repair) {
            out.writeBytes(request.before);
            out.writeBytes(request.after);
            out.writeShort(request.clicks.size());
            for (Click click : request.clicks) {
                out.writeShort(click.slot);
                out.writeByte(click.button);
                out.writeByte(click.mode);
                out.writeBytes(click.expected);
            }
        }
        return out;
    }

    static Request decode(PacketBuffer input, boolean repair) {
        Request request = new Request();
        request.repair = repair;
        request.session = input.readLong();
        request.token = input.readLong();
        request.nonce = input.readLong();
        request.window = input.readInt();
        request.slots = input.readUnsignedShort();
        if (request.slots < 1 || request.slots > MAX_SLOTS || request.nonce < 1)
            throw new IllegalArgumentException("Invalid crafting request");
        if (!repair) {
            request.before = hash(input);
            request.after = hash(input);
            int count = input.readUnsignedShort();
            if (count < 1 || count > MAX_CLICKS || input.readableBytes() != count * 36)
                throw new IllegalArgumentException("Invalid crafting click count");
            for (int i = 0; i < count; i++) {
                Click click = new Click(
                    input.readShort(),
                    input.readUnsignedByte(),
                    input.readUnsignedByte(),
                    hash(input));
                if (!click.allowed(request.slots)) throw new IllegalArgumentException("Invalid crafting click");
                request.clicks.add(click);
            }
        }
        end(input);
        return request;
    }

    private static byte[] hash(PacketBuffer input) {
        byte[] bytes = new byte[InventoryFingerprint.LENGTH];
        input.readBytes(bytes);
        return bytes;
    }

    static PacketBuffer encode(Response response) throws IOException {
        PacketBuffer out = start(RESULT);
        out.writeLong(response.session);
        out.writeLong(response.token);
        out.writeLong(response.nonce);
        out.writeInt(response.window);
        out.writeByte(response.status);
        out.writeShort(response.executed);
        out.writeShort(response.contents.length);
        for (ItemStack stack : response.contents) out.writeItemStackToBuffer(stack);
        out.writeItemStackToBuffer(response.cursor);
        return out;
    }

    static Response response(PacketBuffer input) throws IOException {
        Response response = new Response();
        response.session = input.readLong();
        response.token = input.readLong();
        response.nonce = input.readLong();
        response.window = input.readInt();
        response.status = input.readUnsignedByte();
        response.executed = input.readUnsignedShort();
        int count = input.readUnsignedShort();
        if (count > MAX_SLOTS || response.status > RETIRED || response.executed > MAX_CLICKS)
            throw new IllegalArgumentException("Invalid crafting result");
        response.contents = new ItemStack[count];
        for (int i = 0; i < count; i++) response.contents[i] = input.readItemStackFromBuffer();
        response.cursor = input.readItemStackFromBuffer();
        end(input);
        return response;
    }

    private CraftingProtocol() {}
}
