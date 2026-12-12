package com.benbernard.machineworklist.bootstrap;

import static org.junit.Assert.*;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;

import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public class BonusSparkleTransformerTest {

    @Test
    public void onlyReplacesThePaletteBonusArgumentInTheShippedJar() throws Exception {
        URL jar = new File(System.getProperty("worklist.researchFixture")).toURI()
            .toURL();
        try (URLClassLoader loader = new URLClassLoader(new URL[] { jar }, null)) {
            URL resource = loader.getResource(BonusSparkleTransformer.RESOURCE);
            assertTrue(BonusSparkleTransformer.supported(resource));
            ClassNode node = new ClassNode();
            try (java.io.InputStream input = resource.openStream()) {
                new ClassReader(input).accept(node, 0);
            }
            MethodNode draw = node.methods.stream()
                .filter(m -> m.name.equals("onDrawBackground"))
                .findFirst()
                .get();
            AbstractInsnNode[] before = draw.instructions.toArray();
            assertTrue(BonusSparkleTransformer.patch(node));
            assertFalse(BonusSparkleTransformer.patch(node));
            AbstractInsnNode[] after = draw.instructions.toArray();
            assertEquals(before.length, after.length);
            int changed = 0;
            for (int i = 0; i < before.length; i++) {
                if (before[i] == after[i]) continue;
                changed++;
                assertEquals(Opcodes.ILOAD, before[i].getOpcode());
                assertEquals(14, ((VarInsnNode) before[i]).var);
                int previous = i - 1;
                while (after[previous].getOpcode() < 0) previous--;
                assertEquals(13, ((VarInsnNode) after[previous]).var);
                assertEquals(Opcodes.ICONST_0, after[i].getOpcode());
            }
            assertEquals(1, changed);
        }
    }

    @Test
    public void skipsMissingOrUnrecognizedJars() throws Exception {
        assertFalse(BonusSparkleTransformer.supported(null));
        URL other = new File(System.getProperty("worklist.wheelFixture")).toURI()
            .toURL();
        assertFalse(BonusSparkleTransformer.supported(new URL("jar:" + other + "!/unrelated.class")));
    }
}
