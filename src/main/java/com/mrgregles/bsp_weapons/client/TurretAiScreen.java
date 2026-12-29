package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretAiActionPacket;
import com.mrgregles.bsp_weapons.network.TurretHubActionPacket;
import com.mrgregles.bsp_weapons.network.TurretOrdersPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAiMenu;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The AI block's screen (D763): a tray of whom the turret shoots and one of whom it spares, and a click moves a card across; the
 * names it spares; the turret itself, as it stands, and in a sentence what it was told. Every change is the server's.
 */
public class TurretAiScreen extends AbstractContainerScreen<TurretAiMenu> {
    private static final int PANEL = 0xFF1B1C1E, EDGE = 0xFF4A4D51, DEEP = 0xFF0C0D0E, SLOT = 0xFF101112, DIM = 0xFF3A3D41, MUTED = 0xFFB0B2B4, TEXT = 0xFFF0EEE9, GOLD = 0xFFD0A652,
            GOOD = 0xFF8CCB7E, BAD = 0xFFFF8A6E, KEY = 0xFF2A2C2F, KEY_EDGE = 0xFF6E7377, BLUE = 0xFF9FD8EC, ORANGE = 0xFFFF9A56, CARD = 0xFF232527;
    private static final int TRAY_Y = 39, TRAY_W = 162, TRAY_H = 141, HEAD_H = 17, ACROSS = 4, CARD_W = 37, CARD_H = 38, STEP_X = 39, STEP_Y = 40;
    private static final int[] TRAY_X = {6, 172};
    private static final int HOLLOW_X = 316, HOLLOW_Y = 20, VIEW_X = 6, VIEW_Y = 184, VIEW_W = 74, VIEW_H = 50, RIGHT = 86, RIGHT_W = 248, STATE_Y = 185, NAMES_Y = 197, SAY_Y = 217, KEY_H = 15, MODE_Y = 4;
    /** Creatures made for their faces in a frame: a big pack has hundreds, and each is made once. */
    private static final int MADE_A_FRAME = 2;
    private static final ResourceLocation RAIDER = DefaultPlayerSkin.getDefaultSkin(new UUID(0, 0)), FRIEND = DefaultPlayerSkin.getDefaultSkin(new UUID(0, 3)), ALLY = DefaultPlayerSkin.getDefaultSkin(new UUID(0, 5));

    /** One card: a group of players, or a kind of mob. */
    private record Card(String key, String name, int group, @Nullable EntityType<?> kind) {
    }

    private static final int PLAYERS = 0, HOSTILE = 1, PEACEFUL = 2;

    private final List<Card> cards = new ArrayList<>();
    private final Map<EntityType<?>, LivingEntity> faces = new HashMap<>();
    private final java.util.Set<EntityType<?>> faceless = new java.util.HashSet<>();
    private final List<List<Card>> trays = List.of(new ArrayList<>(), new ArrayList<>());
    private final int[] scroll = new int[2];
    private int made, named;
    private EditBox find, name;
    private float clock, turn;
    private long last;
    @Nullable
    private String moved;
    private float movedAt;

    public TurretAiScreen(TurretAiMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 340;
        imageHeight = 240;
        TurretOrdersPacket.SHOWN = p -> {
            if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.containerMenu instanceof TurretAiMenu m && m.containerId == p.window()) m.told(TurretOrders.load(p.orders()));
        };
        for (String who : new String[]{"you", "team", "allies", "friends", "others"}) cards.add(new Card(who, words("card." + who).getString(), PLAYERS, null));
        List<Card> mobs = new ArrayList<>();
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES) {
            if (TurretOrders.isKind(type)) mobs.add(new Card(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(type)), type.getDescription().getString(), TurretOrders.isHostile(type) ? HOSTILE : PEACEFUL, type));
        }
        mobs.sort(Comparator.comparingInt(Card::group).thenComparing(c -> c.name.toLowerCase(Locale.ROOT)));
        cards.addAll(mobs);
    }

    private static Component words(String tail, Object... args) {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_ai." + tail, args);
    }

    @Override
    protected void init() {
        String sought = find == null ? "" : find.getValue();
        super.init();
        find = field(6, 21, 105, "find", 40);
        find.setValue(sought);
        find.setResponder(s -> scroll[0] = scroll[1] = 0);
        name = field(RIGHT + 60, NAMES_Y, 100, "type_name", 16);
        name.setVisible(false);
    }

    private EditBox field(int x, int y, int w, String hint, int most) {
        EditBox box = new EditBox(font, leftPos + x + 4, topPos + y + 4, w - 8, 10, words(hint));
        box.setBordered(false);
        box.setMaxLength(most);
        box.setHint(words(hint).copy().withStyle(s -> s.withColor(MUTED & 0xFFFFFF)));
        return addWidget(box);
    }

    // ---- what the orders say of a card

    private TurretOrders orders() {
        return menu.orders();
    }

    private boolean locked(Card c) {
        return c.key.equals("you") || c.key.equals("friends");
    }

    private boolean shot(Card c) {
        TurretOrders o = orders();
        if (c.kind != null) return o.shootsKind(c.kind);
        return switch (c.key) {
            case "team" -> !o.sparesTeam();
            case "allies" -> !o.sparesAllies();
            case "others" -> o.shootsOthers();
            default -> false;
        };
    }

    private boolean awake(Card c) {
        return c.kind == null ? orders().mode() != TurretOrders.MOBS : orders().mode() != TurretOrders.PLAYERS;
    }

    /** What it was told, in one sentence. */
    private Component says() {
        List<String> out = new ArrayList<>();
        List<Card> hostile = new ArrayList<>(), peaceful = new ArrayList<>();
        int kinds = 0;
        for (Card c : cards) {
            if (c.group == HOSTILE) kinds++;
            if (!awake(c) || !shot(c)) continue;
            if (c.group == HOSTILE) hostile.add(c);
            else if (c.group == PEACEFUL) peaceful.add(c);
        }
        for (String who : new String[]{"others", "team", "allies"}) for (Card c : cards) if (c.key.equals(who) && awake(c) && shot(c)) out.add(words("says." + who).getString());
        if (kinds > 0 && hostile.size() == kinds) out.add(words("says.every_hostile").getString());
        else list(out, hostile, "says.hostile_kinds");
        list(out, peaceful, "says.peaceful_kinds");
        if (out.isEmpty()) return words("says.nobody");
        if (out.size() > 4) {
            int more = out.size() - 3;
            out.subList(3, out.size()).clear();
            out.add(words("says.more", more).getString());
        }
        return out.size() == 1 ? words("says.one", out.get(0)) : words("says.some", String.join(", ", out.subList(0, out.size() - 1)), out.get(out.size() - 1));
    }

    private static void list(List<String> out, List<Card> of, String many) {
        if (of.size() > 3) out.add(words(many, of.size()).getString());
        else for (Card c : of) out.add(c.name);
    }

    // ---- drawing

    @Override
    protected void containerTick() {
        super.containerTick();
        find.tick();
        name.tick();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long nano = System.nanoTime();
        clock += Math.min(0.1f, (nano - last) / 1e9f);
        last = nano;
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        if (menu.hubPos() == null && in(mouseX, mouseY, HOLLOW_X, HOLLOW_Y, 18, 18)) g.renderTooltip(font, TurretHubScreen.told(ModItems.WIRELESS_UPGRADE.get(), menu.wireless()), java.util.Optional.empty(), mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        bevel(g, x, y, imageWidth, imageHeight, EDGE, DEEP);
        g.drawString(font, title, x + 6, y + 6, GOLD, false);
        for (int i = 0; i < 3; i++) {
            int[] k = mode(i);
            boolean on = orders().mode() == i;
            key(g, x + k[0], y + MODE_Y, k[1], words("mode." + i).getString(), in(mouseX, mouseY, k[0], MODE_Y, k[1], KEY_H), on);
        }
        box(g, x + 6, y + 21, 105, find.isFocused());
        find.render(g, mouseX, mouseY, partial);
        small(g, words("hint").getString(), x + 118, y + 27, MUTED);
        if (menu.hubPos() != null) {
            int w = backW();
            key(g, x + imageWidth - 6 - w, y + 21, w, words("back").getString(), in(mouseX, mouseY, imageWidth - 6 - w, 21, w, KEY_H), false);
        } else hollow(g, x + HOLLOW_X, y + HOLLOW_Y);

        sort();
        made = 0;
        for (int t = 0; t < 2; t++) tray(g, t, mouseX, mouseY);
        view(g, x + VIEW_X, y + VIEW_Y);
        state(g, x + RIGHT, y + STATE_Y);
        names(g, x, y, mouseX, mouseY, partial);
        Component says = says();
        float size = font.split(says, RIGHT_W).size() > 2 ? 0.7f : 1; // a long one is written smaller, never cut
        int line = 0;
        g.pose().pushPose();
        g.pose().translate(x + RIGHT, y + SAY_Y, 0);
        g.pose().scale(size, size, 1);
        for (var part : font.split(says, (int) (RIGHT_W / size))) g.drawString(font, part, 0, line++ * 10, GOLD, false);
        g.pose().popPose();
    }

    /** Opened at a Hub, it has a way back there in place of the hollow, which only whoever stands at the block can reach. */
    private int backW() {
        return font.width(words("back")) + 10;
    }

    /** The hollow for its Wireless Upgrade: a click puts one in from the inventory, or takes it out. */
    private void hollow(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT);
        bevel(g, x, y, 18, 18, 0xFF060607, EDGE);
        TurretHubScreen.upgrade(g, new ItemStack(ModItems.WIRELESS_UPGRADE.get()), x + 1, y + 1, menu.wireless());
        String label = words(menu.wireless() ? "wireless" : "no_wireless").getString();
        small(g, label, x - 4 - font.width(label) / 2, y + 7, menu.wireless() ? BLUE : MUTED);
    }

    private void sort() {
        String sought = find.getValue().strip().toLowerCase(Locale.ROOT);
        for (List<Card> t : trays) t.clear();
        for (Card c : cards) if (sought.isEmpty() || c.name.toLowerCase(Locale.ROOT).contains(sought)) trays.get(shot(c) ? 0 : 1).add(c);
        for (int t = 0; t < 2; t++) scroll[t] = Mth.clamp(scroll[t], 0, Math.max(0, tall(t) - (TRAY_H - HEAD_H - 2)));
    }

    private int tall(int t) {
        return (trays.get(t).size() + ACROSS - 1) / ACROSS * STEP_Y + 3;
    }

    private String sweep(int t) {
        return words(t == 0 ? "spare_all" : "shoot_all").getString();
    }

    private int sweepW(int t) {
        return font.width(sweep(t)) / 2 + 8;
    }

    private void tray(GuiGraphics g, int t, int mouseX, int mouseY) {
        int x = leftPos + TRAY_X[t], y = topPos + TRAY_Y, colour = t == 0 ? 0xFF9A7434 : 0xFF4F7A48;
        g.fill(x, y, x + TRAY_W, y + TRAY_H, 0xFF141516);
        g.fill(x, y, x + TRAY_W, y + HEAD_H, t == 0 ? 0xFF2A2215 : 0xFF1A2518);
        bevel(g, x, y, TRAY_W, TRAY_H, colour, colour);
        g.drawString(font, words(t == 0 ? "shoot" : "spare"), x + 5, y + 5, t == 0 ? 0xFFE3B04E : GOOD, false);
        int w = sweepW(t), kx = TRAY_X[t] + TRAY_W - w - 3;
        g.fill(leftPos + kx, y + 3, leftPos + kx + w, y + 14, in(mouseX, mouseY, kx, TRAY_Y + 3, w, 11) ? 0xFF383B3F : KEY);
        bevel(g, leftPos + kx, y + 3, w, 11, KEY_EDGE, DEEP);
        small(g, sweep(t), leftPos + kx + 4, y + 7, TEXT);

        List<Card> all = trays.get(t);
        int top = y + HEAD_H, bottom = y + TRAY_H - 1;
        if (all.isEmpty()) small(g, words(find.getValue().isBlank() ? "nobody" : "not_here").getString(), x + 6, top + 6, MUTED);
        g.enableScissor(x + 1, top, x + TRAY_W - 1, bottom);
        for (int i = 0; i < all.size(); i++) {
            int cx = x + 3 + i % ACROSS * STEP_X, cy = top + 3 + i / ACROSS * STEP_Y - scroll[t];
            if (cy + CARD_H > top && cy < bottom) card(g, all.get(i), cx, cy, mouseX, mouseY, mouseY >= top && mouseY < bottom);
        }
        g.disableScissor();
        int room = TRAY_H - HEAD_H - 2, tall = tall(t);
        if (tall > room) {
            int h = Math.max(8, room * room / tall), at = (room - h) * scroll[t] / (tall - room);
            g.fill(x + TRAY_W - 3, top + at, x + TRAY_W - 1, top + at + h, KEY_EDGE);
        }
    }

    private void card(GuiGraphics g, Card c, int x, int y, int mouseX, int mouseY, boolean reachable) {
        boolean hover = reachable && mouseX >= x && mouseX < x + CARD_W && mouseY >= y && mouseY < y + CARD_H && !locked(c);
        boolean flash = c.key.equals(moved) && clock - movedAt < 0.28f;
        g.fill(x, y, x + CARD_W, y + CARD_H, hover ? 0xFF2F3235 : CARD);
        bevel(g, x, y, CARD_W, CARD_H, flash ? 0xFFFFFFFF : hover ? GOLD : EDGE, flash ? 0xFFFFFFFF : hover ? GOLD : DEEP);
        if (c.kind != null) face(g, c.kind, x, y);
        else PlayerFaceRenderer.draw(g, skin(c.key), x + 9, y + 5, 19);
        String text = c.name;
        int most = (int) ((CARD_W - 3) / 0.42f);
        if (font.width(text) > most) text = font.plainSubstrByWidth(text, most - font.width("..")) + "..";
        float size = Mth.clamp((CARD_W - 3f) / Math.max(1, font.width(text)), 0.42f, 0.5f);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200); // over the face, which is drawn deep
        g.fill(x + 1, y + CARD_H - 8, x + CARD_W - 1, y + CARD_H - 1, 0xC0141516);
        g.pose().pushPose();
        g.pose().translate(x + (CARD_W - font.width(text) * size) / 2, y + CARD_H - 6, 0);
        g.pose().scale(size, size, 1);
        g.drawString(font, text, 0, 0, locked(c) ? MUTED : TEXT, false);
        g.pose().popPose();
        if (!awake(c)) g.fill(x + 1, y + 1, x + CARD_W - 1, y + CARD_H - 1, 0xA6141516);
        g.pose().popPose();
    }

    private ResourceLocation skin(String who) {
        var player = Minecraft.getInstance().player;
        return switch (who) {
            case "you", "team" -> player == null ? RAIDER : player.getSkinTextureLocation();
            case "allies" -> ALLY;
            case "friends" -> FRIEND;
            default -> RAIDER;
        };
    }

    /** The creature itself, drawn by its own model; one that cannot be made or drawn shows its egg. */
    private void face(GuiGraphics g, EntityType<?> kind, int x, int y) {
        LivingEntity who = faces.get(kind);
        if (who == null && !faceless.contains(kind) && made < MADE_A_FRAME && minecraft != null && minecraft.level != null) {
            made++;
            try {
                Entity e = kind.create(minecraft.level);
                if (e instanceof LivingEntity l) {
                    l.setYRot(0);
                    l.yBodyRot = l.yBodyRotO = l.yHeadRot = l.yHeadRotO = 0;
                    faces.put(kind, who = l);
                } else faceless.add(kind);
            } catch (RuntimeException | LinkageError e) {
                faceless.add(kind); // another mod's creature that cannot live outside a world
            }
        }
        if (who == null) {
            var egg = net.minecraftforge.common.ForgeSpawnEggItem.fromEntityType(kind);
            if (egg != null) g.renderItem(new ItemStack(egg), x + 10, y + 7);
            return;
        }
        float high = Math.max(0.3f, who.getBbHeight()), size = Math.min(24 / high, 26 / Math.max(0.3f, who.getBbWidth()));
        // it looks out of the card, half turned
        Quaternionf stand = new Quaternionf().rotateZ(Mth.PI).rotateX(0.12f).rotateY(0.5f);
        // on strokes of its own: one whose model fails half way leaves nothing of itself on the screen's
        GuiGraphics own = new GuiGraphics(minecraft, g.bufferSource());
        own.pose().last().pose().set(g.pose().last().pose());
        g.flush();
        g.enableScissor(x + 1, y + 1, x + CARD_W - 1, y + CARD_H - 1); // wings and long legs stay on their own card
        try {
            InventoryScreen.renderEntityInInventory(own, x + CARD_W / 2, y + 4 + Math.round((25 + high * size) / 2), Math.max(1, Math.round(size)), stand, null, who);
        } catch (RuntimeException | LinkageError e) {
            faces.remove(kind);
            faceless.add(kind);
            minecraft.getEntityRenderDispatcher().setRenderShadow(true);
        } finally {
            g.disableScissor();
        }
    }

    @Nullable
    private TurretBaseBlockEntity base() {
        return menu.base() != null && minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(menu.base()) instanceof TurretBaseBlockEntity be ? be : null;
    }

    /** The turret it runs, pointing where it points. */
    private void view(GuiGraphics g, int x, int y) {
        g.fillGradient(x, y, x + VIEW_W, y + VIEW_H, 0xFF5D6164, 0xFF2C2E31);
        bevel(g, x, y, VIEW_W, VIEW_H, DEEP, EDGE);
        TurretBaseBlockEntity base = base();
        TurretSpec spec = base == null ? null : TurretItem.specOf(base.turret());
        if (spec == null) return;
        boolean live = menu.doing() >= TurretAiBlockEntity.WATCHING && menu.doing() < TurretAiBlockEntity.WRECKED;
        var pointing = live ? base.gun().drawn(clock) : base.gun().shown();
        double kick = TurretBaseRenderer.kick(base.gun().sinceFired());
        g.flush();
        g.enableScissor(x + 1, y + 1, x + VIEW_W - 1, y + VIEW_H - 1);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x + VIEW_W / 2f, y + VIEW_H / 2f, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1));
        pose.scale(1.35f, 1.35f, 1.35f);
        pose.mulPose(Axis.XP.rotation(0.3f));
        pose.mulPose(Axis.YP.rotation(-0.5f - turn));
        pose.translate(0, -13, 0);
        Lighting.setupFor3DItems();
        TurretShapes.Brush brush = new TurretShapes.Brush(pose.last(), LightTexture.FULL_BRIGHT, false);
        ItemStack chassis = TurretAssemblerRenderer.item(spec.part(PartKind.CHASSIS));
        int glow = chassis.isEmpty() ? 0x9FC4D2 : PartItem.glowOf(chassis);
        brush.metalColour = chassis.isEmpty() ? 0xB8B8B8 : PartItem.colourOf(chassis);
        brush.cellColour = live ? TurretAssemblerRenderer.mix(0x1B2226, glow, 0.86f + 0.14f * Mth.sin(clock * 3.2f)) : 0x1B2226;
        var solid = g.bufferSource().getBuffer(RenderType.solid());
        TurretLook.compose(spec, pointing.turn(), live ? pointing.up() : -0.3, kick, false, true, (shape, at) -> brush.draw(solid, shape, at));
        g.flush();
        pose.popPose();
        g.disableScissor();
    }

    private void state(GuiGraphics g, int x, int y) {
        int doing = menu.doing();
        EntityType<?> at = menu.target();
        String text = switch (doing) {
            case TurretAiBlockEntity.UNLINKED -> words("state.unlinked").getString();
            case TurretAiBlockEntity.NO_TURRET -> words("state.no_turret").getString();
            case TurretAiBlockEntity.WRECKED -> words("state.wrecked").getString();
            case TurretAiBlockEntity.STOPPED -> words("state.stopped").getString();
            case TurretAiBlockEntity.NO_POWER -> words("state.no_power").getString();
            case TurretAiBlockEntity.NO_ROUNDS -> words("state.no_rounds").getString();
            case TurretAiBlockEntity.SHOOTING -> words("state.shooting", at == null ? "" : at.getDescription()).getString();
            case TurretAiBlockEntity.MANNED -> words("state.manned").getString();
            case TurretAiBlockEntity.HELD -> words("state.held").getString();
            default -> words("state.watching").getString();
        };
        int colour = switch (doing) {
            case TurretAiBlockEntity.WATCHING, TurretAiBlockEntity.MANNED -> BLUE;
            case TurretAiBlockEntity.SHOOTING -> ORANGE;
            case TurretAiBlockEntity.HELD -> MUTED;
            case TurretAiBlockEntity.UNLINKED, TurretAiBlockEntity.NO_TURRET -> GOLD;
            default -> BAD;
        };
        small(g, text, x, y + 3, colour);
    }

    // ---- the names

    private record Tag(int x, int w, @Nullable UUID who, String text) {
    }

    /** + NAME and the names after it, at half size, from {@code named} on: as many as fit. */
    private List<Tag> tags() {
        List<Tag> out = new ArrayList<>();
        int x = RIGHT + font.width(words("names").getString()) / 2 + 5;
        String add = words("add").getString();
        out.add(new Tag(x, font.width(add) / 2 + 8, null, add));
        if (name.isVisible()) return out;
        x += font.width(add) / 2 + 11;
        List<Map.Entry<UUID, String>> all = List.copyOf(orders().names().entrySet());
        named = Mth.clamp(named, 0, Math.max(0, all.size() - 1));
        for (int i = named; i < all.size(); i++) {
            String text = all.get(i).getValue() + " x";
            int w = font.width(text) / 2 + 8;
            if (x + w > RIGHT + RIGHT_W) break;
            out.add(new Tag(x, w, all.get(i).getKey(), text));
            x += w + 3;
        }
        return out;
    }

    private void names(GuiGraphics g, int x, int y, int mouseX, int mouseY, float partial) {
        small(g, words("names").getString(), x + RIGHT, y + NAMES_Y + 6, MUTED);
        List<Tag> all = tags();
        for (Tag t : all) {
            boolean hover = in(mouseX, mouseY, t.x, NAMES_Y, t.w, KEY_H);
            g.fill(x + t.x, y + NAMES_Y, x + t.x + t.w, y + NAMES_Y + KEY_H, SLOT);
            bevel(g, x + t.x, y + NAMES_Y, t.w, KEY_H, hover ? GOLD : DIM, hover ? GOLD : DIM);
            small(g, t.text, x + t.x + 4, y + NAMES_Y + 6, t.who == null ? GOLD : TEXT);
        }
        if (!name.isVisible()) return;
        Tag add = all.get(0);
        name.setX(x + add.x + add.w + 7);
        box(g, x + add.x + add.w + 3, y + NAMES_Y, 108, true);
        name.render(g, mouseX, mouseY, partial);
    }

    // ---- the player's hand

    private int[] mode(int i) {
        int w2 = font.width(words("mode.2").getString()) + 10, w1 = font.width(words("mode.1").getString()) + 10, w0 = font.width(words("mode.0").getString()) + 10, right = imageWidth - 6;
        return i == 2 ? new int[]{right - w2, w2} : i == 1 ? new int[]{right - w2 - 2 - w1, w1} : new int[]{right - w2 - w1 - 4 - w0, w0};
    }

    private void send(int action, String what) {
        send(action, what, false);
    }

    private void send(int action, String what, boolean shoot) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        WeaponsNetwork.CHANNEL.sendToServer(new TurretAiActionPacket(menu.pos(), action, what, shoot));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean typing = name.isVisible();
        setFocused(null);
        find.setFocused(false);
        if (button == 0) {
            if (menu.hubPos() != null && in(mouseX, mouseY, imageWidth - 6 - backW(), 21, backW(), KEY_H)) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
                WeaponsNetwork.CHANNEL.sendToServer(TurretHubActionPacket.of(menu.hubPos(), TurretHubActionPacket.BACK, menu.pos(), false));
                return true;
            }
            if (menu.hubPos() == null && in(mouseX, mouseY, HOLLOW_X, HOLLOW_Y, 18, 18)) {
                send(TurretAiActionPacket.UPGRADE, "", !menu.wireless());
                return true;
            }
            for (int i = 0; i < 3; i++) if (in(mouseX, mouseY, mode(i)[0], MODE_Y, mode(i)[1], KEY_H)) {
                send(TurretAiActionPacket.MODE, String.valueOf(i));
                return true;
            }
            for (int t = 0; t < 2; t++) {
                int w = sweepW(t);
                if (in(mouseX, mouseY, TRAY_X[t] + TRAY_W - w - 3, TRAY_Y + 3, w, 11)) {
                    send(t == 0 ? TurretAiActionPacket.SPARE_MOBS : TurretAiActionPacket.SHOOT_HOSTILE, "");
                    return true;
                }
                Card c = at(t, mouseX, mouseY);
                if (c == null) continue;
                if (locked(c)) return true;
                moved = c.key;
                movedAt = clock;
                send(c.kind != null ? TurretAiActionPacket.KIND : c.key.equals("team") ? TurretAiActionPacket.TEAM : c.key.equals("allies") ? TurretAiActionPacket.ALLIES : TurretAiActionPacket.OTHERS, c.kind != null ? c.key : "", t == 1); // to the other tray
                return true;
            }
            for (Tag tag : tags()) if (in(mouseX, mouseY, tag.x, NAMES_Y, tag.w, KEY_H)) {
                if (tag.who != null) send(TurretAiActionPacket.UNNAME, tag.who.toString());
                else if (typing) enter();
                else {
                    name.setVisible(true);
                    name.setValue("");
                    setFocused(name);
                    name.setFocused(true);
                }
                return true;
            }
        }
        if (find.mouseClicked(mouseX, mouseY, button)) {
            setFocused(find);
            find.setFocused(true);
            return true;
        }
        if (typing && name.mouseClicked(mouseX, mouseY, button)) {
            setFocused(name);
            name.setFocused(true);
            return true;
        }
        name.setVisible(false);
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void enter() {
        if (!name.getValue().isBlank()) send(TurretAiActionPacket.NAME, name.getValue().strip());
        name.setValue("");
        name.setVisible(false);
        setFocused(null);
    }

    @Nullable
    private Card at(int t, double mouseX, double mouseY) {
        double mx = mouseX - leftPos - TRAY_X[t] - 3, my = mouseY - topPos - TRAY_Y - HEAD_H;
        if (mx < 0 || my < 0 || my >= TRAY_H - HEAD_H - 1) return null;
        my += scroll[t] - 3;
        int across = (int) (mx / STEP_X), down = (int) Math.floor(my / STEP_Y);
        if (my < 0 || across >= ACROSS || mx - across * STEP_X >= CARD_W || my - down * STEP_Y >= CARD_H) return null;
        int i = down * ACROSS + across;
        return i < trays.get(t).size() ? trays.get(t).get(i) : null;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double by) {
        for (int t = 0; t < 2; t++) if (in(mouseX, mouseY, TRAY_X[t], TRAY_Y, TRAY_W, TRAY_H)) {
            scroll[t] -= (int) Math.signum(by) * 20;
            return true;
        }
        if (in(mouseX, mouseY, RIGHT, NAMES_Y, RIGHT_W, KEY_H)) {
            named -= (int) Math.signum(by);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, by);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (in(mouseX, mouseY, VIEW_X, VIEW_Y, VIEW_W, VIEW_H)) {
            turn += (float) dx * 0.02f;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    /** While a field is typed in, no key does anything else: the inventory key is a letter too. */
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        EditBox typed = name.isVisible() && name.isFocused() ? name : find.isFocused() ? find : null;
        if (typed == null) return super.keyPressed(key, scan, mods);
        if (key == InputConstants.KEY_ESCAPE) {
            typed.setFocused(false);
            setFocused(null);
            name.setVisible(false);
            return true;
        }
        if (typed == name && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            enter();
            return true;
        }
        typed.keyPressed(key, scan, mods);
        return true;
    }

    private boolean in(double mouseX, double mouseY, int x, int y, int w, int h) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---- strokes

    private static void box(GuiGraphics g, int x, int y, int w, boolean typed) {
        g.fill(x, y, x + w, y + KEY_H, SLOT);
        bevel(g, x, y, w, KEY_H, typed ? GOLD : 0xFF060607, typed ? GOLD : EDGE);
    }

    private static void bevel(GuiGraphics g, int x, int y, int w, int h, int light, int dark) {
        g.fill(x, y, x + w, y + 1, light);
        g.fill(x, y, x + 1, y + h, light);
        g.fill(x, y + h - 1, x + w, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h, dark);
    }

    private void key(GuiGraphics g, int x, int y, int w, String label, boolean hover, boolean on) {
        g.fill(x, y, x + w, y + KEY_H, on ? 0xFF17181A : hover ? 0xFF383B3F : KEY);
        bevel(g, x, y, w, KEY_H, on ? DEEP : KEY_EDGE, on ? KEY_EDGE : DEEP);
        g.drawString(font, label, x + 5, y + 4, on ? GOLD : TEXT, false);
    }

    private void small(GuiGraphics g, String text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg
    }
}
