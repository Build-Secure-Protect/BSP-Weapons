package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The mod's file carries the access transformer that opens the game's placement of an item in the hand to the first-person
 * driver (WP-14f F5): without it in the jar a client would fail the moment it drew a held weapon. The calls themselves are client
 * only, and the build fails without the transformer.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class AccessTransformerGameTests {
    @GameTest(template = SetupGameTests.EMPTY, batch = "access_transformer")
    public void the_mod_carries_the_access_transformer_for_the_hands_placement(GameTestHelper h) throws IOException {
        Path at = ModList.get().getModFileById(BspWeapons.MODID).getFile().findResource("META-INF", "accesstransformer.cfg");
        h.assertTrue(Files.exists(at), "META-INF/accesstransformer.cfg is in the mod's file: " + at);
        List<String> lines = Files.readAllLines(at);
        String owner = "public net.minecraft.client.renderer.ItemInHandRenderer ";
        String args = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V";
        h.assertTrue(lines.stream().anyMatch(l -> l.startsWith(owner + "m_109382_" + args)), "it opens applyItemArmTransform: " + lines);
        h.assertTrue(lines.stream().anyMatch(l -> l.startsWith(owner + "m_109335_" + args)), "and applyItemArmAttackTransform: " + lines);
        h.assertTrue(lines.stream().filter(l -> !l.isBlank() && !l.startsWith("#")).count() == 2, "and nothing else of the game's: " + lines);
        h.succeed();
    }
}
