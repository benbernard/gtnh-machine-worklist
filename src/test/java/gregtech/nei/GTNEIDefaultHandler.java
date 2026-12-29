package gregtech.nei;

import net.minecraft.item.ItemStack;

import codechicken.nei.PositionedStack;

/** Test stand-in with the field and method names the mod reads from GregTech 5.09.51.482 by reflection. */
public final class GTNEIDefaultHandler {

    private GTNEIDefaultHandler() {}

    public static class FixedPositionedStack extends PositionedStack {

        public final int mChance;
        public final int realStackSize;

        public FixedPositionedStack(ItemStack stack, int x, int y, int chance) {
            super(stack, x, y);
            mChance = chance;
            realStackSize = stack.stackSize;
        }

        public boolean isNotConsumed() {
            return false;
        }

        public boolean isFluid() {
            return false;
        }
    }
}
