package com.benbernard.machineworklist;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

final class SnapshotScreen extends WorklistGui {

    private final WorklistScreen parent;
    private final RememberedStorage storage = RememberedStorage.INSTANCE;
    private String location;
    private String feedback;

    SnapshotScreen(WorklistScreen parent, String location) {
        this.parent = parent;
        this.location = location;
    }

    @Override
    protected GuiScreen parentScreen() {
        return parent;
    }

    @Override
    public void initGui() {
        List<String> locations = new ArrayList<>(storage.store.snapshots.keySet());
        if (!locations.contains(location)) location = locations.isEmpty() ? null : locations.get(0);
        buttonList.clear();
        buttonList.add(new GuiButton(0, width - 68, 10, 56, 20, "Back"));
        addCloseButton();
        GuiButton previous = new GuiButton(1, 14, 85, 76, 20, "Previous");
        GuiButton next = new GuiButton(2, 94, 85, 76, 20, "Next");
        previous.enabled = next.enabled = locations.size() > 1;
        buttonList.add(previous);
        buttonList.add(next);
        int actionWidth = Math.min(102, (width - 36) / 3);
        GuiButton setDefault = new GuiButton(3, 14, 113, actionWidth, 20, "Set default");
        setDefault.enabled = location != null && !location.equals(storage.store.defaultLocation)
            && !storage.missing(storage.store.snapshots.get(location));
        buttonList.add(setDefault);
        GuiButton unsetDefault = new GuiButton(4, 18 + actionWidth, 113, actionWidth, 20, "Unset default");
        unsetDefault.enabled = !storage.store.defaultLocation.isEmpty();
        buttonList.add(unsetDefault);
        GuiButton clear = new GuiButton(5, 22 + actionWidth * 2, 113, actionWidth, 20, "Clear snapshot");
        clear.enabled = location != null;
        buttonList.add(clear);
    }

    static String age(long timestamp) {
        long seconds = Math.max(0, (System.currentTimeMillis() - timestamp) / 1000);
        if (seconds < 60) return seconds + "s ago";
        if (seconds < 3600) return seconds / 60 + "m ago";
        if (seconds < 86400) return seconds / 3600 + "h ago";
        return seconds / 86400 + "d ago";
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        drawRect(0, 0, width, height, 0xff101723);
        drawString(fontRendererObj, "INVENTORY SNAPSHOTS", 14, 14, 0x67dbc4);
        InventorySnapshots.Snapshot selected = storage.store.snapshots.get(location);
        String name = selected == null ? "No snapshots in this world." : selected.label;
        drawString(fontRendererObj, fontRendererObj.trimStringToWidth(name, width - 28), 14, 40, 0xffffff);
        if (selected != null) {
            drawString(
                fontRendererObj,
                ContainerLocation.label(location) + " / " + age(selected.seen),
                14,
                54,
                0xa9b7cb);
            String status = storage.missing(selected) ? "Container missing at its saved location"
                : location.equals(storage.store.defaultLocation) ? "Default for all worklists" : "Saved container";
            drawString(fontRendererObj, status, 14, 68, 0xa9b7cb);
        }
        if (storage.warning != null || feedback != null) fontRendererObj
            .drawSplitString(storage.warning != null ? storage.warning : feedback, 14, 143, width - 28, 0xe9bd72);
        fontRendererObj.drawSplitString(
            "Remembered stock is for planning. Items moved to your inventory since the last refresh may count twice.",
            14,
            164,
            width - 28,
            0xa9b7cb);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == 0) {
            returnTo(parent);
            return;
        }
        if (button.id == 1 || button.id == 2) {
            List<String> locations = new ArrayList<>(storage.store.snapshots.keySet());
            location = locations
                .get(Math.floorMod(locations.indexOf(location) + (button.id == 1 ? -1 : 1), locations.size()));
            feedback = null;
        } else {
            if (button.id == 3) {
                storage.store.defaultLocation = location;
                feedback = "Default set.";
            } else if (button.id == 4) {
                storage.store.defaultLocation = "";
                feedback = "Default unset.";
            } else if (button.id == 5) {
                storage.store.clear(location);
                feedback = "Snapshot cleared.";
            }
            storage.save();
        }
        initGui();
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (focusKey(key)) return;
        if (key == Keyboard.KEY_ESCAPE) returnTo(parent);
    }
}
