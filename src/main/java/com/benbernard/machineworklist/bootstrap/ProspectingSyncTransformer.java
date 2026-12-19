package com.benbernard.machineworklist.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

/** Shares the existing cache object's monitor with network writes, world saves and the live import. */
public final class ProspectingSyncTransformer implements RfbClassTransformer {

    private static final String CACHE = "com.sinthoras.visualprospecting.database.";
    private static final String SHA256 = "0fbf4324f9d33c4b01f415732f01b21118ebfa74b20303125c0287a763f9e6a5";
    private static final String MARKER = "machineworklistWorldSync";

    @Override
    public String id() {
        return "prospecting-world-sync";
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return (name.equals(CACHE + "WorldCache") || name.equals(CACHE + "ClientCache")) && handle.isPresent();
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        if (!shouldTransformClass(loader, context, manifest, name, handle) || !enabled()) return;
        URL resource = loader.asURLClassLoader()
            .getResource(name.replace('.', '/') + ".class");
        if (supported(resource)) synchronizeCache(handle.getNode());
    }

    private static boolean enabled() {
        Path base = Paths.get(".minecraft-sync-live");
        try {
            String session = new String(Files.readAllBytes(base.resolve("session")), StandardCharsets.US_ASCII).trim();
            return UUID.fromString(session)
                .toString()
                .equals(session) && Files.isDirectory(base.resolve(session))
                && !Files.exists(
                    base.resolve(session)
                        .resolve("closed"));
        } catch (IOException | IllegalArgumentException unavailable) {
            return false;
        }
    }

    private static boolean supported(URL resource) {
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
            return SHA256.equals(String.format("%064x", new java.math.BigInteger(1, digest.digest())));
        } catch (IOException | NoSuchAlgorithmException unavailable) {
            return false;
        }
    }

    static void synchronizeCache(ClassNode node) {
        if (node.name.endsWith("/WorldCache") && !addSaveHandoff(node)) return;
        for (MethodNode method : node.methods) {
            if (!method.name.startsWith("<")
                && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0) {
                method.access |= Opcodes.ACC_SYNCHRONIZED;
            }
        }
        node.fields.add(
            new FieldNode(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC,
                MARKER,
                "Z",
                null,
                1));
    }

    private static boolean addSaveHandoff(ClassNode node) {
        String nbt = "Lnet/minecraft/nbt/NBTTagCompound;";
        String writeArguments = "(Ljava/io/File;" + nbt;
        MethodInsnNode read = null;
        MethodInsnNode write = null;
        MethodInsnNode list = null;
        MethodInsnNode isFile = null;
        MethodNode load = null;
        MethodNode save = null;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode call)) continue;
                if (method.name.equals("loadVeinCache") && call.owner.equals("java/io/File")) {
                    if (call.name.equals("listFiles") && call.desc.equals("()[Ljava/io/File;")) list = call;
                    if (call.name.equals("isFile") && call.desc.equals("()Z")) isFile = call;
                }
                if (!call.owner.equals("com/sinthoras/visualprospecting/Utils")) continue;
                if (method.name.equals("loadVeinCache") && call.name.equals("readNBT")
                    && call.desc.equals("(Ljava/io/File;)" + nbt)) {
                    if (read != null) return false;
                    read = call;
                    load = method;
                }
                if (method.name.equals("saveVeinCache") && call.name.equals("writeNBT")
                    && call.desc.equals(writeArguments + ")V")) {
                    if (write != null) return false;
                    write = call;
                    save = method;
                }
            }
        }
        if (read == null || write == null || list == null || isFile == null) return false;
        String bridge = "com/benbernard/machineworklist/MinecraftWorldSync";
        patchRead(load, read, bridge, "readDimension", nbt);
        patchRead(load, list, bridge, "listDimensions", "[Ljava/io/File;");
        patchRead(load, isFile, bridge, "hasDimension", "Z");
        load.maxStack++;
        // Retain the same NBT VisualProspecting just handed to its own writer.
        save.instructions.insertBefore(write, new InsnNode(Opcodes.DUP2));
        InsnList capture = new InsnList();
        capture.add(new VarInsnNode(Opcodes.ALOAD, 0));
        capture.add(
            new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                bridge,
                "dimensionSaved",
                writeArguments + "Ljava/lang/Object;)V",
                false));
        save.instructions.insert(write, capture);
        save.maxStack += 3;
        return true;
    }

    private static void patchRead(MethodNode load, MethodInsnNode call, String bridge, String name, String result) {
        load.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
        load.instructions.set(
            call,
            new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                bridge,
                name,
                "(Ljava/io/File;Ljava/lang/Object;)" + result,
                false));
    }

}
