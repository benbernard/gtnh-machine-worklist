package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import cofh.api.energy.IEnergyContainerItem;
import ic2.api.item.ElectricItem;
import ic2.api.item.IElectricItem;

/** Worn pieces as the display link sends them, read from real stacks inside the Forge class loader. */
public final class ArmorReadoutProbe {

    private ArmorReadoutProbe() {}

    /** Charge lives in the tag, as it does for IndustrialCraft and GregTech items. Wear mirrors it. */
    private static final class Powered extends Item implements IElectricItem {

        final double capacity;

        Powered(double capacity) {
            this.capacity = capacity;
            setMaxDamage(27);
        }

        @Override
        public double getMaxCharge(ItemStack stack) {
            if (stack.hasTagCompound() && stack.getTagCompound()
                .getBoolean("broken")) throw new IllegalStateException("No charge for you");
            return capacity;
        }
    }

    private static final class Flux extends Item implements IEnergyContainerItem {

        @Override
        public int getEnergyStored(ItemStack container) {
            return 30000;
        }

        @Override
        public int getMaxEnergyStored(ItemStack container) {
            return 120000;
        }
    }

    private static final class Tank extends Item implements IFluidContainerItem {

        int held;

        Tank() {
            setMaxDamage(27);
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            return held == 0 ? null : new FluidStack(FluidRegistry.WATER, held);
        }

        @Override
        public int getCapacity(ItemStack container) {
            return 30000;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
            return null;
        }
    }

    /** Neither damageable nor a known store, but it draws a bar of its own. */
    private static final class Gauge extends Item {

        @Override
        public boolean showDurabilityBar(ItemStack stack) {
            return true;
        }

        @Override
        public double getDurabilityForDisplay(ItemStack stack) {
            return 0.36;
        }
    }

    private static ItemStack charged(Item item, double charge) {
        ItemStack stack = new ItemStack(item);
        stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound()
            .setDouble("charge", charge);
        return stack;
    }

    private static void check(ItemStack stack, Integer percent, String kind) {
        ArmorReadout.Piece piece = ArmorReadout.read(stack);
        assertEquals(percent, piece.percent);
        assertEquals(kind, piece.kind);
        assertTrue(piece.key, piece.key.startsWith("armor:"));
    }

    public static void readsChargeFuelAndWearAsPercentages() {
        ElectricItem.manager = stack -> stack.getTagCompound()
            .getDouble("charge");
        // Charge wins over the wear bar that an electric item also carries.
        ItemStack nano = charged(new Powered(1_000_000), 400_000);
        nano.setItemDamage(3);
        check(nano, 40, "energy");
        check(charged(new Powered(10_000_000), 10_000_000), 100, "energy");
        check(charged(new Powered(10_000_000), 9_999_999), 99, "energy");
        check(charged(new Powered(10_000_000), 1), 1, "energy");
        check(charged(new Powered(10_000_000), 0), 0, "energy");
        // A chargeable class whose stack holds nothing, such as a GregTech item without electric stats.
        ItemStack inert = charged(new Powered(0), 0);
        inert.setItemDamage(9);
        check(inert, 67, "durability");
        check(new ItemStack(new Flux()), 25, "energy");
        Tank jetpack = new Tank();
        check(new ItemStack(jetpack), 0, "fuel");
        jetpack.held = 18000;
        check(new ItemStack(jetpack), 60, "fuel");

        ItemStack iron = new ItemStack(Items.iron_chestplate);
        check(iron, 100, "durability");
        iron.setItemDamage(60);
        check(iron, 75, "durability");
        iron.setItemDamage(iron.getMaxDamage());
        check(iron, 0, "durability");
        iron.setTagCompound(new NBTTagCompound());
        iron.getTagCompound()
            .setBoolean("Unbreakable", true);
        check(iron, null, null);
        check(new ItemStack(new Item()), null, null);
        check(new ItemStack(new Gauge()), 64, "durability");

        assertEquals(1, ArmorReadout.percent(0.004, 1));
        assertEquals(99, ArmorReadout.percent(0.996, 1));
        assertEquals(26, ArmorReadout.percent(0.255, 1));
        assertEquals(0, ArmorReadout.percent(5, 0));
        assertEquals(0, ArmorReadout.percent(Double.NaN, 10));
        assertEquals(100, ArmorReadout.percent(12, 10));
    }

    public static void brokenPieceIsItsIconAlone() {
        ElectricItem.manager = stack -> { throw new IllegalStateException("No charge for you"); };
        check(charged(new Powered(1000), 10), null, null);
        ElectricItem.manager = stack -> 10;
        ItemStack odd = charged(new Powered(1000), 10);
        odd.getTagCompound()
            .setBoolean("broken", true);
        java.util.Set<?> warnings = (java.util.Set<?>) hidden(StackGuard.class, "reported");
        int logs = warnings.size();
        check(odd, null, null);
        assertEquals(logs + 1, warnings.size());
        // Wear changes the damage of a piece many times. It is still one warning.
        for (int damage = 1; damage <= 20; damage++) {
            odd.setItemDamage(damage);
            check(odd, null, null);
        }
        assertEquals(logs + 1, warnings.size());
        // The gateway is absent until IndustrialCraft finishes loading.
        ElectricItem.manager = null;
        check(charged(new Powered(1000), 10), 100, "durability");
    }

    private static Object hidden(Class<?> owner, String name) {
        try {
            java.lang.reflect.Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    public static void iconNameIgnoresChargeAndWearButFollowsTheLook() {
        ItemStack iron = new ItemStack(Items.iron_chestplate);
        String fresh = ArmorReadout.key(iron);
        iron.setItemDamage(200);
        iron.setTagCompound(new NBTTagCompound());
        iron.getTagCompound()
            .setDouble("charge", 12345);
        assertEquals(fresh, ArmorReadout.key(iron));
        assertNotEquals(fresh, ArmorReadout.key(new ItemStack(Items.iron_helmet)));
        iron.getTagCompound()
            .setTag("ench", new NBTTagList());
        iron.addEnchantment(net.minecraft.enchantment.Enchantment.protection, 1);
        assertNotEquals(fresh, ArmorReadout.key(iron));

        ItemStack plain = new ItemStack(Items.leather_boots), dyed = new ItemStack(Items.leather_boots);
        Items.leather_boots.func_82813_b(dyed, 0x3355ff);
        assertNotEquals(ArmorReadout.key(plain), ArmorReadout.key(dyed));
        dyed.setItemDamage(40);
        ItemStack worn = new ItemStack(Items.leather_boots);
        Items.leather_boots.func_82813_b(worn, 0x3355ff);
        assertEquals(ArmorReadout.key(worn), ArmorReadout.key(dyed));
    }

    public static void sampleReadsOnChangeAndTwiceASecond() {
        ArmorReadout.reset();
        ItemStack boots = new ItemStack(Items.iron_boots), chest = new ItemStack(Items.iron_chestplate);
        chest.setItemDamage(120);
        ItemStack[] worn = { boots, null, chest, new ItemStack(Items.diamond_helmet) };
        ArmorReadout.Piece[] first = ArmorReadout.sample(worn);
        assertEquals(4, first.length);
        // Helmet, chestplate, leggings, boots.
        assertEquals(ArmorReadout.key(worn[3]), first[0].key);
        assertEquals(Integer.valueOf(50), first[1].percent);
        assertNull(first[2]);
        assertEquals(ArmorReadout.key(boots), first[3].key);
        assertEquals(
            "[{\"key\":\"" + first[0].key
                + "\",\"percent\":100,\"kind\":\"durability\"},{\"key\":\""
                + first[1].key
                + "\",\"percent\":50,\"kind\":\"durability\"},null,{\"key\":\""
                + first[3].key
                + "\",\"percent\":100,\"kind\":\"durability\"}]",
            new com.google.gson.Gson().toJson(first));

        // Wear applied in place waits for the next reading. Nothing is read in between.
        chest.setItemDamage(180);
        for (int tick = 1; tick < 10; tick++) assertSame(first, ArmorReadout.sample(worn));
        ArmorReadout.Piece[] second = ArmorReadout.sample(worn);
        assertNotSame(first, second);
        assertEquals(Integer.valueOf(25), second[1].percent);

        // A slot update from the server is another stack object, and shows at once.
        worn[1] = new ItemStack(Items.golden_leggings);
        ArmorReadout.Piece[] third = ArmorReadout.sample(worn);
        assertEquals(Integer.valueOf(100), third[2].percent);
        worn[2] = null;
        assertNull(ArmorReadout.sample(worn)[1]);

        // The display keeps fewer icons than the game remembers sending. A piece that was off may have lost
        // its icon there, so putting it on sends the icon again. A slot update for a piece left on does not.
        @SuppressWarnings("unchecked")
        java.util.Set<String> sent = (java.util.Set<String>) hidden(DisplayIcons.class, "sent");
        java.util.Map<?, ?> queue = (java.util.Map<?, ?>) hidden(DisplayIcons.class, "pending");
        String name = ArmorReadout.key(chest);
        queue.clear();
        sent.add(name);
        worn[2] = chest;
        assertEquals(name, ArmorReadout.sample(worn)[1].key);
        assertTrue(queue.containsKey(name));
        queue.clear();
        sent.add(name);
        worn[2] = chest.copy();
        assertEquals(name, ArmorReadout.sample(worn)[1].key);
        assertFalse(queue.containsKey(name));
        queue.clear();
        sent.clear();

        // A reconnecting display is sent the worn set again.
        ArmorReadout.Piece[] before = ArmorReadout.sample(worn);
        ArmorReadout.reset();
        assertNotSame(before, ArmorReadout.sample(worn));
    }
}
