package com.benbernard.machineworklist;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/** Runs on the display worker. No AWT, which must not start beside the game's window on macOS. */
final class Png {

    private Png() {}

    /** Pixels are straight RGBA as OpenGL returns them, bottom row first. */
    static byte[] encode(int width, int height, byte[] rgba) {
        int stride = width * 4;
        if (width < 1 || height < 1 || rgba.length != stride * height) throw new IllegalArgumentException("size");
        byte[] rows = new byte[(stride + 1) * height];
        for (int y = 0; y < height; y++) {
            int from = (height - 1 - y) * stride, to = y * (stride + 1) + 1;
            System.arraycopy(rgba, from, rows, to, stride);
            // Translucent overlays leave partial coverage on the opaque recipe frame. Only its corners are clear.
            for (int alpha = to + 3; alpha < to + stride; alpha += 4) if (rows[alpha] != 0) rows[alpha] = (byte) 255;
        }
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        ByteArrayOutputStream packed = new ByteArrayOutputStream(rows.length / 8 + 64);
        try {
            deflater.setInput(rows);
            deflater.finish();
            byte[] block = new byte[65536];
            while (!deflater.finished()) packed.write(block, 0, deflater.deflate(block));
        } finally {
            deflater.end();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(packed.size() + 64);
        out.write(new byte[] { (byte) 137, 80, 78, 71, 13, 10, 26, 10 }, 0, 8);
        chunk(
            out,
            "IHDR",
            ByteBuffer.allocate(13)
                .putInt(width)
                .putInt(height)
                .put(new byte[] { 8, 6, 0, 0, 0 })
                .array());
        chunk(out, "IDAT", packed.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        out.write(
            ByteBuffer.allocate(4)
                .putInt(data.length)
                .array(),
            0,
            4);
        out.write(name, 0, 4);
        out.write(data, 0, data.length);
        out.write(
            ByteBuffer.allocate(4)
                .putInt((int) crc.getValue())
                .array(),
            0,
            4);
    }
}
