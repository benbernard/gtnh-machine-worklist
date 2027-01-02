package thaumcraft.common.items.wands;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Optional mod boundary for the headless Forge test. */
public class ItemWandCasting extends Item {

    public int getMaxVis(ItemStack stack) {
        return stack.getTagCompound()
            .hasKey("sceptre") ? 7500 : 5000;
    }
}
