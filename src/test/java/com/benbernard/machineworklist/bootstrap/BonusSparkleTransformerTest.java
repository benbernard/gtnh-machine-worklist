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
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public class BonusSparkleTransformerTest {

    @Test
    public void onlyFiltersThePaletteBonusArgumentInTheShippedJar() throws Exception {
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
            assertEquals(before.length + 1, after.length);
            int index = 0;
            while (index < before.length && before[index] == after[index]) index++;
            assertEquals(Opcodes.ILOAD, after[index - 1].getOpcode());
            assertEquals(14, ((VarInsnNode) after[index - 1]).var);
            MethodInsnNode filter = (MethodInsnNode) after[index];
            assertEquals(Opcodes.INVOKESTATIC, filter.getOpcode());
            assertEquals("com/benbernard/machineworklist/ClientConfig", filter.owner);
            assertEquals("renderedBonus", filter.name);
            assertEquals("(I)I", filter.desc);
            draw.instructions.remove(filter);
            assertArrayEquals(before, draw.instructions.toArray());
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
