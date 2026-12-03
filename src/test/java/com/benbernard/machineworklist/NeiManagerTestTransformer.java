package com.benbernard.machineworklist;

import net.minecraft.launchwrapper.IClassTransformer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Supply NEI's manager accessor in the isolated runtime without its GUI/render transformer. */
public class NeiManagerTestTransformer implements IClassTransformer {

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (!"codechicken.nei.guihook.GuiContainerManager".equals(name)) return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("getManager")
                || !method.desc.startsWith("(Lnet/minecraft/client/gui/inventory/GuiContainer;")) continue;
            method.instructions.clear();
            method.tryCatchBlocks.clear();
            if (method.localVariables != null) method.localVariables.clear();
            method.instructions.add(new TypeInsnNode(Opcodes.NEW, node.name));
            method.instructions.add(new InsnNode(Opcodes.DUP));
            method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            method.instructions.add(
                new MethodInsnNode(
                    Opcodes.INVOKESPECIAL,
                    node.name,
                    "<init>",
                    "(Lnet/minecraft/client/gui/inventory/GuiContainer;)V",
                    false));
            method.instructions.add(new InsnNode(Opcodes.ARETURN));
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
