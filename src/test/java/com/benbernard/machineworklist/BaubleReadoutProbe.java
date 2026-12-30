package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import ic2.api.item.ElectricItem;
import ic2.api.item.IElectricItem;

/** Worn baubles as the display link sends them. No Baubles class is on the test class path. */
public final class BaubleReadoutProbe {

    private BaubleReadoutProbe() {}

    private static final long SECOND = 1_000_000_000L;

    /** Stands in for baubles.api.BaublesApi, found by name as the real one is. */
    public static final class Api {

        static IInventory worn;
        static boolean broken;
        static int calls;

        public static IInventory getBaubles(EntityPlayer player) {
            calls++;
            if (broken) throw new IllegalStateException("No baubles for you");
            return worn;
        }
    }

    /** Stands in for baubles.api.expanded.BaubleExpandedSlots. */
    public static final class Slots {

        public static String getSlotType(int slot) {
            return slot == 0 ? "amulet" : slot < 3 ? "ring" : slot == 3 ? "belt" : "unknown";
        }
    }

    private static final class Powered extends Item implements IElectricItem {

        static int asked;

        @Override
        public double getMaxCharge(ItemStack stack) {
            asked++;
            return 1000;
        }
    }

    /** The Baubles inventory screen: a container with a slot of the worn inventory. */
    private static final class Screen extends Container {

        Screen(IInventory inventory) {
            addSlotToContainer(new Slot(inventory, 0, 0, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    private static ItemStack charged(Item item, double charge) {
        ItemStack stack = new ItemStack(item);
        stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound()
            .setDouble("charge", charge);
        return stack;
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

    private static void forget() {
        // A world left: nothing is remembered of the last one.
        BaubleReadout.sample((EntityPlayer) null);
    }

    public static void withoutBaublesNothingIsReadOrLogged() {
        try {
            Class.forName("baubles.api.BaublesApi");
            fail("This test must run without Baubles");
        } catch (ClassNotFoundException expected) {
            // The pack without the mod.
        }
        java.util.Set<?> warnings = (java.util.Set<?>) hidden(StackGuard.class, "reported");
        int logs = warnings.size();
        BaubleReadout.Access.look("baubles.api.BaublesApi", "baubles.api.expanded.BaubleExpandedSlots");
        assertTrue(BaubleReadout.Access.absent());
        for (int tick = 0; tick < 100; tick++) {
            assertNull(BaubleReadout.sample((EntityPlayer) null));
            BaubleReadout.watch(null);
            assertNull(BaubleReadout.Access.inventory(null));
        }
        assertEquals(logs, warnings.size());
        // The live line then has no baubles at all, which is what a released display is sent today.
        Line line = new Line();
        line.baubles = BaubleReadout.sample((EntityPlayer) null);
        assertEquals("{}", new com.google.gson.Gson().toJson(line));
    }

    private static final class Line {

        BaubleReadout.Worn[] baubles;
    }

    public static void occupiedSlotsGoOutWithTypeNameAndLevel() {
        forget();
        ElectricItem.manager = stack -> stack.getTagCompound()
            .getDouble("charge");
        BaubleReadout.Access.look(Api.class.getName(), Slots.class.getName());
        Api.worn = new InventoryBasic("baubles", false, 20);
        Api.broken = false;
        assertSame(Api.worn, BaubleReadout.Access.inventory(null));

        // Nothing worn is an empty list, not an absent one: the display then knows Baubles is there.
        assertEquals(0, BaubleReadout.sample(Api.worn, null, 0).length);

        ItemStack ring = new ItemStack(Items.gold_nugget), booster = charged(new Powered(), 870);
        ItemStack worn = new ItemStack(Items.shears);
        worn.setItemDamage(worn.getMaxDamage() / 2);
        Api.worn.setInventorySlotContents(1, booster);
        Api.worn.setInventorySlotContents(3, ring);
        Api.worn.setInventorySlotContents(19, worn);
        BaubleReadout.Worn[] sent = BaubleReadout.sample(Api.worn, null, 0);
        assertEquals(3, sent.length);
        assertEquals(1, sent[0].slot);
        assertEquals("ring", sent[0].type);
        assertEquals(ArmorReadout.key(booster), sent[0].key);
        assertEquals(Integer.valueOf(87), sent[0].percent);
        assertEquals("energy", sent[0].kind);
        assertEquals(Integer.valueOf(0), sent[0].age);
        // A plain bauble is its icon and name: it has no level that could be old.
        assertEquals("belt", sent[1].type);
        assertEquals(ring.getDisplayName(), sent[1].name);
        assertNull(sent[1].percent);
        assertNull(sent[1].age);
        // A slot Baubles gives no type has none.
        assertEquals(19, sent[2].slot);
        assertNull(sent[2].type);
        assertEquals("durability", sent[2].kind);
        assertEquals(
            "{\"slot\":3,\"type\":\"belt\",\"key\":\"" + sent[1].key + "\",\"name\":\"" + sent[1].name + "\"}",
            new com.google.gson.Gson().toJson(sent[1]));
        assertTrue(
            new com.google.gson.Gson().toJson(sent[0])
                .endsWith(",\"percent\":87,\"kind\":\"energy\",\"age\":0}"));

        // More slots than this reads, as another Baubles might have: no failure, and the first ones are read.
        IInventory huge = new InventoryBasic("baubles", false, 200);
        huge.setInventorySlotContents(150, ring);
        huge.setInventorySlotContents(BaubleReadout.SLOTS - 1, ring);
        sent = BaubleReadout.sample(huge, null, 0);
        assertEquals(1, sent.length);
        assertEquals(BaubleReadout.SLOTS - 1, sent[0].slot);
    }

    public static void levelCarriesItsAgeUntilTheServerSendsTheStackAgain() {
        forget();
        ElectricItem.manager = stack -> stack.getTagCompound()
            .getDouble("charge");
        BaubleReadout.Access.look(Api.class.getName(), Slots.class.getName());
        IInventory slots = new InventoryBasic("baubles", false, 20);
        ItemStack booster = charged(new Powered(), 870);
        slots.setInventorySlotContents(0, booster);
        long now = 1000 * SECOND;
        BaubleReadout.Worn[] first = BaubleReadout.sample(slots, null, now);
        assertEquals(Integer.valueOf(0), first[0].age);

        // Nothing is read between readings, and a reading within the same minute says the same.
        for (int tick = 1; tick < 10; tick++) assertSame(first, BaubleReadout.sample(slots, null, now + tick));
        BaubleReadout.Worn[] second = BaubleReadout.sample(slots, null, now + 59 * SECOND);
        assertNotSame(first, second);
        assertEquals(Integer.valueOf(0), second[0].age);
        for (int tick = 1; tick < 10; tick++) BaubleReadout.sample(slots, null, now + 61 * SECOND);
        assertEquals(Integer.valueOf(1), BaubleReadout.sample(slots, null, now + 61 * SECOND)[0].age);

        // The client's own copy can change in place, as an item that spends charge on both sides does. The
        // level follows at the next reading, and its age still counts from what the server last sent.
        booster.getTagCompound()
            .setDouble("charge", 500);
        for (int tick = 1; tick < 10; tick++) BaubleReadout.sample(slots, null, now + 3600 * SECOND);
        BaubleReadout.Worn[] hour = BaubleReadout.sample(slots, null, now + 3600 * SECOND);
        assertEquals(Integer.valueOf(50), hour[0].percent);
        assertEquals(Integer.valueOf(60), hour[0].age);

        // Another display connects: it is sent the set again, and the age is not forgotten.
        BaubleReadout.reset();
        assertEquals(Integer.valueOf(60), BaubleReadout.sample(slots, null, now + 3600 * SECOND)[0].age);

        // The server sends the slot again, as at login and when a bauble is put on: another stack object.
        now += 3600 * SECOND;
        slots.setInventorySlotContents(0, charged(new Powered(), 300));
        BaubleReadout.Worn[] fresh = BaubleReadout.sample(slots, null, now);
        assertEquals(Integer.valueOf(30), fresh[0].percent);
        assertEquals(Integer.valueOf(0), fresh[0].age);

        // With the Baubles screen open the server sends every change, so the level is current: no age.
        now += 600 * SECOND;
        for (int tick = 1; tick < 10; tick++) BaubleReadout.sample(slots, null, now);
        assertEquals(Integer.valueOf(10), BaubleReadout.sample(slots, null, now)[0].age);
        Container screen = new Screen(slots);
        BaubleReadout.Worn[] opened = BaubleReadout.sample(slots, screen, now + 1);
        assertNull(opened[0].age);
        assertEquals(Integer.valueOf(30), opened[0].percent);
        slots.setInventorySlotContents(0, charged(new Powered(), 290));
        assertEquals(Integer.valueOf(29), BaubleReadout.sample(slots, screen, now + 2)[0].percent);
        // A chest holds none of these slots, and tells nothing about them.
        Container chest = new Screen(new InventoryBasic("chest", false, 1));
        // Closing starts the count again from the moment the screen closed.
        now += 300 * SECOND;
        BaubleReadout.Worn[] closed = BaubleReadout.sample(slots, chest, now);
        assertEquals(Integer.valueOf(0), closed[0].age);
        for (int tick = 1; tick < 10; tick++) BaubleReadout.sample(slots, chest, now + 120 * SECOND);
        assertEquals(Integer.valueOf(2), BaubleReadout.sample(slots, chest, now + 120 * SECOND)[0].age);

        // Botania sends a worn mana ring again whenever mana moves, which can be every tick. Only that slot is
        // read then: the others keep their reading until the next one that is due.
        slots.setInventorySlotContents(5, charged(new Powered(), 600));
        BaubleReadout.Worn[] both = BaubleReadout.sample(slots, null, now + 120 * SECOND);
        assertEquals(2, both.length);
        int calls = Powered.asked;
        for (int tick = 1; tick < 9; tick++) {
            slots.setInventorySlotContents(5, charged(new Powered(), 600 - tick));
            BaubleReadout.Worn[] next = BaubleReadout.sample(slots, null, now + 120 * SECOND + tick);
            assertSame(both[0], next[0]);
            assertNotSame(both[1], next[1]);
            assertEquals(Integer.valueOf(0), next[1].age);
        }
        assertEquals(calls + 8, Powered.asked);
        slots.setInventorySlotContents(5, null);

        // While no display is connected the slots are still watched, so a later display gets the true age.
        forget();
        BaubleReadout.watch(slots, null, now);
        for (int tick = 1; tick < 50; tick++) BaubleReadout.watch(slots, null, now + tick * SECOND);
        assertEquals(Integer.valueOf(4), BaubleReadout.sample(slots, null, now + 240 * SECOND)[0].age);
    }

    public static void iconsAreAskedForLikeArmorAndAChangedBaublesIsOneWarning() {
        forget();
        ElectricItem.manager = stack -> stack.getTagCompound()
            .getDouble("charge");
        BaubleReadout.Access.look(Api.class.getName(), Slots.class.getName());
        IInventory slots = new InventoryBasic("baubles", false, 20);
        ItemStack ring = new ItemStack(Items.gold_nugget);
        slots.setInventorySlotContents(2, ring);
        @SuppressWarnings("unchecked")
        java.util.Set<String> sent = (java.util.Set<String>) hidden(DisplayIcons.class, "sent");
        java.util.Map<?, ?> queue = (java.util.Map<?, ?>) hidden(DisplayIcons.class, "pending");
        String name = ArmorReadout.key(ring);
        queue.clear();
        sent.clear();
        BaubleReadout.sample(slots, null, 0);
        assertTrue(queue.containsKey(name));
        // The display has it. The server sending the same bauble again does not send the icon again.
        queue.clear();
        sent.add(name);
        slots.setInventorySlotContents(2, ring.copy());
        BaubleReadout.sample(slots, null, 0);
        assertFalse(queue.containsKey(name));
        // Taken off and put on again, the display may have dropped it.
        slots.setInventorySlotContents(2, null);
        assertEquals(0, BaubleReadout.sample(slots, null, 0).length);
        slots.setInventorySlotContents(2, ring);
        BaubleReadout.sample(slots, null, 0);
        assertTrue(queue.containsKey(name));
        queue.clear();
        sent.clear();

        // A Baubles whose entry point throws is one warning and no baubles, on every later tick too.
        java.util.Set<?> warnings = (java.util.Set<?>) hidden(StackGuard.class, "reported");
        Api.worn = slots;
        Api.broken = true;
        int logs = warnings.size(), calls = Api.calls;
        for (int tick = 0; tick < 50; tick++) assertNull(BaubleReadout.Access.inventory(null));
        assertEquals(logs + 1, warnings.size());
        assertEquals(calls + 1, Api.calls);
        assertTrue(BaubleReadout.Access.absent());
        Api.broken = false;
    }
}
