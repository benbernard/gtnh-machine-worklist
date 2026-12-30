package cofh.api.energy;

import net.minecraft.item.ItemStack;

/** Test stand-in with the two readings of the CoFH interface that the mod binds to by name. */
public interface IEnergyContainerItem {

    int getEnergyStored(ItemStack container);

    int getMaxEnergyStored(ItemStack container);
}
