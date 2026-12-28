package com.benbernard.machineworklist.bootstrap;

import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

/** Observe the draw calls themselves, after providers, cancellation and visibility checks. */
public final class DisplayTransformer implements RfbClassTransformer {

    private static final String WAILA = "mcp.mobius.waila.overlay.Tooltip";
    private static final String NEI = "codechicken.nei.guihook.GuiContainerManager";
    private static final String WIDGET = "codechicken.nei.recipe.NEIRecipeWidget";
    private static final String ITEMS = "codechicken.nei.ItemsTooltipLineHandler";
    private static final String FONT = "net.minecraft.client.gui.FontRenderer";
    private static final String HOOK = "com/benbernard/machineworklist/DisplayCapture";

    @Override
    public String id() {
        return "display";
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return (WAILA.equals(name) || NEI
            .equals(name) || ITEMS.equals(name) || WIDGET.equals(name) || FONT.equals(name) || "bbu".equals(name))
            && handle.isPresent();
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        if (shouldTransformClass(loader, context, manifest, name, handle)) patch(handle.getNode());
    }

    private static MethodInsnNode call(String name, String args) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, name, "(" + args + ")V", false);
    }

    static void patch(ClassNode node) {
        String name = node.name.replace('/', '.');
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions.toArray())
                if (i instanceof MethodInsnNode c && HOOK.equals(c.owner)) return;
        }
        for (MethodNode m : node.methods) {
            InsnList code = new InsnList();
            if (name.equals(WAILA) && m.name.equals("draw") && m.desc.equals("()V")) {
                for (String field : new String[] { "lines", "stack" }) {
                    FieldNode f = node.fields.stream()
                        .filter(candidate -> candidate.name.equals(field))
                        .findFirst()
                        .orElse(null);
                    if (f == null || !f.desc.startsWith("L")) return;
                    code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    code.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, f.name, f.desc));
                }
                code.add(call("waila", "Ljava/lang/Object;Ljava/lang/Object;"));
            } else if (name.equals(NEI) && m.name.equals("renderToolTips") && m.desc.equals("(II)V")) {
                for (AbstractInsnNode i : m.instructions.toArray()) if (i instanceof MethodInsnNode c) {
                    InsnList hook = new InsnList();
                    if (c.name.equals("getStackMouseOver")) {
                        hook.add(new InsnNode(Opcodes.DUP));
                        hook.add(call("subject", "Ljava/lang/Object;"));
                        m.instructions.insert(i, hook);
                    } else if (c.name.equals("drawPagedTooltip")
                        || (c.owner.equals("java/util/function/Consumer") && c.name.equals("accept"))) {
                            hook.add(new InsnNode(Opcodes.DUP));
                            hook.add(call("hover", "Ljava/lang/Object;"));
                            m.instructions.insertBefore(i, hook);
                        }
                }
            } else if (name.equals(ITEMS) && m.name.equals("draw") && m.desc.equals("(II)V")) {
                code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                code.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "label", "Ljava/lang/String;"));
                code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                code.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "items", "Ljava/util/List;"));
                code.add(call("group", "Ljava/lang/String;Ljava/util/List;"));
            } else if (name.equals(WIDGET) && m.name.equals("draw") && m.desc.equals("(II)V")) {
                code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                code.add(new VarInsnNode(Opcodes.ILOAD, 1));
                code.add(new VarInsnNode(Opcodes.ILOAD, 2));
                code.add(call("widget", "Ljava/lang/Object;II"));
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    if (i instanceof MethodInsnNode draw && draw.name.equals("drawItem")
                        && draw.owner.equals(NEI.replace('.', '/'))) {
                        m.instructions.insertBefore(i, call("beginSlot", ""));
                        m.instructions.insert(i, call("endSlot", ""));
                    }
                    if (i.getOpcode() == Opcodes.RETURN) m.instructions.insertBefore(i, call("endWidget", ""));
                }
            } else if ((name.equals(FONT) || name.equals("bbu")) && m.desc.equals("(Ljava/lang/String;IIIZ)I")
                && (m.name.equals("drawString") || m.name.equals("func_85187_a") || m.name.equals("a"))) {
                    code.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    code.add(call("recipeText", "Ljava/lang/String;"));
                } else continue;
            m.instructions.insert(code);
            m.maxStack += 3;
        }
    }
}
