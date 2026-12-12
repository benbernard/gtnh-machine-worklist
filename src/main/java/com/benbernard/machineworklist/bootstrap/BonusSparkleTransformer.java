package com.benbernard.machineworklist.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

/** Suppress the bonus indicator in both research table palettes in Research Tweaks 1.3.0. */
public final class BonusSparkleTransformer implements RfbClassTransformer {

    static final String TARGET = "elan.tweaks.thaumcraft.research.frontend.integration.table.gui.component.AspectPalletUIComponent";
    static final String RESOURCE = TARGET.replace('.', '/') + ".class";
    private static final String JAR_SHA256 = "a3cbc376cf160003e5c36777bb4d090af7703422b96a02d9394b0b00bad6d748";

    @Override
    public String id() {
        return "hide-bonus-aspect-sparkle";
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return TARGET.equals(name) && handle.isPresent();
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        if (!shouldTransformClass(loader, context, manifest, name, handle)) return;
        if (supported(
            loader.asURLClassLoader()
                .getResource(RESOURCE))
            && patch(handle.getNode())) {
            System.out.println("[Machine Worklist] Enabled research table sparkle configuration.");
        }
    }

    // Pin the shipped jar because the Kotlin compiler's local variable slots can change between builds.
    static boolean supported(URL resource) {
        if (resource == null || !"jar".equals(resource.getProtocol())) return false;
        try {
            URL jar = ((JarURLConnection) resource.openConnection()).getJarFileURL();
            if (!"file".equals(jar.getProtocol())) return false;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = jar.openStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            }
            return JAR_SHA256.equals(new java.math.BigInteger(1, digest.digest()).toString(16));
        } catch (IOException | NoSuchAlgorithmException | RuntimeException unavailable) {
            return false;
        }
    }

    static boolean patch(ClassNode node) {
        if (node == null || !TARGET.replace('.', '/')
            .equals(node.name)) return false;
        for (MethodNode method : node.methods) {
            if (!"onDrawBackground".equals(method.name)) continue;
            // drawTag(aspect, amount, bonusAmount, ...). Preserve the pair and all availability checks.
            AbstractInsnNode bonus = null;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.ILOAD || ((VarInsnNode) insn).var != 14) continue;
                AbstractInsnNode amount = insn.getPrevious();
                while (amount != null && amount.getOpcode() < 0) amount = amount.getPrevious();
                if (bonus != null || amount == null
                    || amount.getOpcode() != Opcodes.ILOAD
                    || ((VarInsnNode) amount).var != 13) return false;
                bonus = insn;
            }
            if (bonus == null) return false;
            if (bonus.getNext() instanceof MethodInsnNode) return false;
            method.instructions.insert(
                bonus,
                new MethodInsnNode(
                    Opcodes.INVOKESTATIC,
                    "com/benbernard/machineworklist/ClientConfig",
                    "renderedBonus",
                    "(I)I",
                    false));
            return true;
        }
        return false;
    }
}
