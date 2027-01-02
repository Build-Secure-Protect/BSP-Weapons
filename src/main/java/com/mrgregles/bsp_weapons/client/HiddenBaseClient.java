package com.mrgregles.bsp_weapons.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mrgregles.bsp_weapons.network.HiddenSideAskPacket;
import com.mrgregles.bsp_weapons.network.HiddenSidePacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.Disguising;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** What a client knows of hidden turret bases: which are its own side's, by asking of each it looks at; their colours; and what the game's own debug lines say of one that is not. */
public final class HiddenBaseClient {
    /** Ticks an answer holds, and from one question to the next while none has come. */
    private static final int HOLDS = 100, AGAIN = 20;
    private static final Map<BlockPos, Answer> ANSWERS = new HashMap<>();
    private static long now;

    private record Answer(boolean ours, long asked, long heard) {
    }

    private HiddenBaseClient() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener(HiddenBaseModel::register);
        modBus.addListener(HiddenBaseClient::onColours);
        Disguising.Known.TEST = HiddenBaseClient::ours;
        HiddenBaseBlockEntity.STEPS = HiddenBaseNoise::moved;
        com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity.STEPS = SiegeNoise::moved;
        com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity.STEPS = AlarmSirens::ticked;
        HiddenSidePacket.SHOWN = p -> ANSWERS.put(p.main().immutable(), new Answer(p.ours(), now, now));
        MinecraftForge.EVENT_BUS.addListener(HiddenBaseClient::onTick);
        MinecraftForge.EVENT_BUS.addListener(LateLight::stage);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW, SiegeBeamLight::stage); // over the turrets, which are drawn in the same stage
        MinecraftForge.EVENT_BUS.addListener(HiddenBaseClient::onDebug);
        MinecraftForge.EVENT_BUS.addListener(HiddenBaseScreen::onSaid);
        MinecraftForge.EVENT_BUS.addListener(SiegeTurretScreen::onSaid);
        MinecraftForge.EVENT_BUS.addListener(AlarmScreen::onSaid);
        MinecraftForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> { if (e.getLevel().isClientSide()) ANSWERS.clear(); });
    }

    /** Whether the base whose main space is here is known to be of this player's side; asks the server where that is not known, or was long ago. */
    private static boolean ours(BlockPos main) {
        Answer was = ANSWERS.get(main);
        boolean stale = was == null || (now - was.heard >= HOLDS && now - was.asked >= AGAIN);
        if (stale && Minecraft.getInstance().getConnection() != null) {
            ANSWERS.put(main.immutable(), was == null ? new Answer(false, now, now - HOLDS) : new Answer(was.ours, now, was.heard));
            WeaponsNetwork.CHANNEL.sendToServer(new HiddenSideAskPacket(main.immutable()));
        }
        return was != null && was.ours;
    }

    /** Asked of whatever is under the crosshair, so that it is known before the first click. */
    private static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        now++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockState state = mc.level.getBlockState(hit.getBlockPos());
        if (state.getBlock() instanceof Disguising block) ours(block.main(hit.getBlockPos(), state));
    }

    // ---- colours: a disguise keeps its own, such as grass's by its biome. A face's quads carry which face they are of

    private static final int MARK = 1 << 24;

    static int tint(Direction side, int of) {
        return MARK | side.ordinal() << 16 | of & 0xFFFF;
    }

    private static void onColours(RegisterColorHandlersEvent.Block event) {
        BlockColors all = event.getBlockColors();
        event.register((state, level, pos, tint) -> colour(all, level, pos, tint), ModBlocks.SMALL_HIDDEN_BASE.get(), ModBlocks.LARGE_HIDDEN_BASE.get(), ModBlocks.SIEGE_HIDDEN_BASE.get(), ModBlocks.FOLD_OUT_ALARM.get());
    }

    private static int colour(BlockColors all, BlockAndTintGetter level, BlockPos pos, int tint) {
        if (level == null || pos == null || !(level.getBlockEntity(pos) instanceof Disguised it)) return -1;
        if ((tint & MARK) != 0) {
            BlockState as = it.disguise().face(Direction.values()[tint >> 16 & 7]);
            return as == null ? -1 : all.getColor(as, level, pos, tint & 0xFFFF);
        }
        BlockState as = it.disguise().whole(); // dust: the game leaves a grass block's uncoloured, for it is earth
        return as == null || as.is(Blocks.GRASS_BLOCK) ? -1 : all.getColor(as, level, pos, tint);
    }

    // ---- the game's debug screen names the block looked at: another side's base is named as what it shows

    private static void onDebug(CustomizeGuiOverlayEvent.DebugText event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getCameraEntity() == null) return;
        if (!(mc.getCameraEntity().pick(20, 0, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockState as = Disguising.passesFor(mc.level, hit.getBlockPos(), hit.getDirection(), mc.player);
        if (as == null) return;
        List<String> lines = event.getRight();
        int from = lines.indexOf(String.valueOf(BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(hit.getBlockPos()).getBlock())));
        if (from < 0) return;
        int to = from;
        while (to < lines.size() && !lines.get(to).isEmpty()) to++;
        lines.subList(from, to).clear();
        lines.addAll(from, said(as));
    }

    /** The game's own lines for a block: its id, its properties, its tags. */
    static List<String> said(BlockState as) {
        List<String> out = new ArrayList<>();
        out.add(String.valueOf(BuiltInRegistries.BLOCK.getKey(as.getBlock())));
        as.getValues().forEach((property, value) -> {
            String v = net.minecraft.Util.getPropertyName(property, value);
            out.add(property.getName() + ": " + (Boolean.TRUE.equals(value) ? ChatFormatting.GREEN + v : Boolean.FALSE.equals(value) ? ChatFormatting.RED + v : v));
        });
        as.getTags().forEach(t -> out.add("#" + t.location()));
        return out;
    }
}
