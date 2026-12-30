package ic2.api.item;

import net.minecraft.item.ItemStack;

/** Test stand-in with the signature IndustrialCraft 2.2.828 declares. The mod binds to it by name. */
public interface IElectricItem {

    double getMaxCharge(ItemStack stack);
}
