package com.benbernard.machineworklist;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.world.World;

/** Includes both coordinates of a double chest, ordered independently of the opened half. */
final class ContainerLocation {

    private static final int[][] CHEST_NEIGHBORS = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

    private ContainerLocation() {}

    static String at(World world, int x, int y, int z, boolean doubleChest) {
        Block block = world.getBlock(x, y, z);
        String first = coordinates(x, y, z);
        String second = "";
        if (doubleChest && block instanceof BlockChest) {
            for (int[] offset : CHEST_NEIGHBORS) {
                int adjacentX = x + offset[0], adjacentZ = z + offset[1];
                if (world.getBlock(adjacentX, y, adjacentZ) == block) {
                    second = coordinates(adjacentX, y, adjacentZ);
                    break;
                }
            }
            if (second.isEmpty()) return null;
        }
        return key(world.provider.dimensionId, first, second, Block.blockRegistry.getNameForObject(block));
    }

    static String key(int dimension, String first, String second, String block) {
        if (!second.isEmpty() && first.compareTo(second) > 0) {
            String swap = first;
            first = second;
            second = swap;
        }
        return dimension + ";" + first + ";" + second + ";" + block;
    }

    static String label(String location) {
        String[] parts = location.split(";", -1);
        return "dim " + parts[0] + " @ " + parts[1];
    }

    static boolean missing(World world, String location) {
        String[] parts = location.split(";", -1);
        if (world.provider.dimensionId != Integer.parseInt(parts[0])) return false;
        return changed(world, parts[1], parts[3]) || changed(world, parts[2], parts[3]);
    }

    private static boolean changed(World world, String position, String block) {
        if (position.isEmpty()) return false;
        String[] coordinates = position.split(",");
        int x = Integer.parseInt(coordinates[0]), y = Integer.parseInt(coordinates[1]),
            z = Integer.parseInt(coordinates[2]);
        // Vanilla's client chunk provider reports chunkExists even for its empty placeholder.
        net.minecraft.world.chunk.Chunk chunk = world.getChunkFromBlockCoords(x, z);
        return !chunk.isEmpty()
            && !block.equals(Block.blockRegistry.getNameForObject(chunk.getBlock(x & 15, y, z & 15)));
    }

    private static String coordinates(int x, int y, int z) {
        return x + "," + y + "," + z;
    }
}
