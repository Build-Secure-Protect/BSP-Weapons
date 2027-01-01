package com.mrgregles.bsp_weapons.network;

import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.Augment;
import com.mrgregles.bsp_weapons.parts.BandDefaults;
import com.mrgregles.bsp_weapons.parts.Catalyst;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.parts.Modifiers;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.turret.TurretPattern;
import com.mrgregles.bsp_weapons.turret.TurretTraits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The part data a client needs for icons and tooltips (materials, bands, part types), sent when a player joins and on
 * every {@code /reload}. Lists are capped on the reading side so a bad packet cannot ask for more than a few thousand
 * entries. Patterns and catalysts feed the assembler's screen; augments name and tint the chips (protocol 2); part costs,
 * chip ingredients and engram signatures feed the fabricator's needs line (protocol 3); a class's heat a shot, whether it is
 * automatic and its muzzles tell the client how the weapon is held and fired (protocol 4); what its slug goes through, its
 * early shot, shove, kick, whether it may be sprinted with, its kind of damage and its stock's rounds, and what a part adds to
 * what a slug goes through (protocol 7); the turrets, and what a turret's part weighs, carries and spends (protocol 16); what a Siege turret's part works with (protocol 31).
 */
public record WeaponDataPacket(Map<ResourceLocation, WeaponMaterial> materials, Map<Integer, BandDefaults> bands, Map<ResourceLocation, PartType> partTypes,
                               Map<ResourceLocation, Pattern> patterns, Map<ResourceLocation, Catalyst> catalysts, Map<ResourceLocation, Augment> augments,
                               Map<ResourceLocation, TurretPattern> turrets) {
    public static final int MAX_ENTRIES = 4096;

    public static WeaponDataPacket current() {
        return new WeaponDataPacket(WeaponData.materials(), WeaponData.bands(), WeaponData.partTypes(), WeaponData.patterns(), WeaponData.catalysts(), WeaponData.augments(), WeaponData.turrets());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(materials.size());
        for (WeaponMaterial m : materials.values()) {
            buf.writeResourceLocation(m.id());
            buf.writeResourceLocation(m.tag());
            buf.writeByte(m.band());
            buf.writeInt(m.colour());
            buf.writeVarInt(kindsMask(m.kinds()));
            buf.writeVarInt(m.modifiers().size());
            for (Map.Entry<PartKind, Modifiers> e : m.modifiers().entrySet()) {
                buf.writeByte(e.getKey().ordinal());
                writeModifiers(buf, e.getValue());
            }
            buf.writeUtf(m.trait(), 64);
        }
        buf.writeVarInt(bands.size());
        for (BandDefaults b : bands.values()) {
            buf.writeByte(b.band());
            buf.writeVarInt(b.byKind().size());
            for (Map.Entry<PartKind, Modifiers> e : b.byKind().entrySet()) {
                buf.writeByte(e.getKey().ordinal());
                writeModifiers(buf, e.getValue());
            }
            writeModifiers(buf, b.any());
        }
        buf.writeVarInt(partTypes.size());
        for (PartType t : partTypes.values()) {
            buf.writeResourceLocation(t.id());
            buf.writeByte(t.kind().ordinal());
            writeModifiers(buf, t.modifiers());
            buf.writeVarInt(t.classes().size());
            for (ResourceLocation c : t.classes()) buf.writeResourceLocation(c);
            buf.writeBoolean(t.holdsEnergy());
            buf.writeVarInt(t.cost());
            buf.writeByte(t.through());
            buf.writeDouble(t.disrupt());
            TurretTraits u = t.turret();
            buf.writeBoolean(u != null);
            if (u != null) {
                for (int v : new int[]{u.weight(), u.carries(), u.energy(), u.rounds(), u.uses(), u.arc()}) buf.writeVarInt(v);
                buf.writeBoolean(u.fullCircle());
                buf.writeVarInt(u.pellets());
                buf.writeVarInt(u.chassis().size());
                for (ResourceLocation c : u.chassis()) buf.writeResourceLocation(c);
                buf.writeUtf(u.with(), 16);
                buf.writeDouble(u.slows());
                buf.writeBoolean(u.held());
            }
            buf.writeBoolean(t.extra() != null);
            if (t.extra() != null) t.extra().write(buf);
        }
        buf.writeVarInt(patterns.size());
        for (Pattern p : patterns.values()) {
            buf.writeResourceLocation(p.id());
            buf.writeByte(p.kind().ordinal());
            buf.writeVarInt(p.slots().size());
            for (PartKind k : p.slots()) buf.writeByte(k.ordinal());
            for (Stat s : Stat.values()) buf.writeDouble(p.base().get(s));
            buf.writeBoolean(p.signature() != null);
            if (p.signature() != null) p.signature().write(buf);
            buf.writeDouble(p.shotHeat());
            buf.writeDouble(p.shotWear());
            buf.writeDouble(p.hipSpread());
            buf.writeBoolean(p.automatic());
            buf.writeByte(p.muzzles());
            buf.writeDouble(p.damageGrowth());
            buf.writeBoolean(p.round() != null);
            if (p.round() != null) buf.writeResourceLocation(p.round());
            buf.writeByte(p.through());
            buf.writeDouble(p.passLoss());
            buf.writeDouble(p.earlyShot());
            buf.writeDouble(p.shove());
            buf.writeDouble(p.kick());
            buf.writeBoolean(p.noSprint());
            buf.writeBoolean(p.damageType() != null);
            if (p.damageType() != null) buf.writeResourceLocation(p.damageType());
            buf.writeDouble(p.stockRounds());
            buf.writeBoolean(p.shoulder());
            buf.writeDouble(p.damageCap());
            buf.writeBoolean(p.chargeInWait());
            buf.writeBoolean(p.pulse() != null);
            if (p.pulse() != null) { buf.writeDouble(p.pulse().energy()); buf.writeDouble(p.pulse().growth()); buf.writeDouble(p.pulse().disruptCap()); buf.writeDouble(p.pulse().drainCap()); }
            buf.writeBoolean(p.overheat() != null);
            if (p.overheat() != null) { buf.writeDouble(p.overheat().coolSeconds()); buf.writeVarInt(p.overheat().lockTicks()); buf.writeVarInt(p.overheat().wear()); }
            buf.writeBoolean(p.slung());
            buf.writeBoolean(p.blast() != null);
            if (p.blast() != null) for (double r : p.blast().radius()) buf.writeDouble(r);
            buf.writeBoolean(p.roundsOnly());
        }
        buf.writeVarInt(catalysts.size());
        for (Catalyst c : catalysts.values()) {
            buf.writeResourceLocation(c.id());
            buf.writeUtf(c.ingredient(), 128);
            for (Rarity r : Rarity.values()) buf.writeVarInt(c.weight(r));
            buf.writeInt(c.colour());
        }
        buf.writeVarInt(augments.size());
        for (Augment a : augments.values()) {
            buf.writeResourceLocation(a.id());
            writeModifiers(buf, a.modifiers());
            int kinds = 0;
            for (WeaponKind k : a.kinds()) kinds |= 1 << k.ordinal();
            buf.writeByte(kinds);
            buf.writeVarInt(a.classes().size());
            for (ResourceLocation c : a.classes()) buf.writeResourceLocation(c);
            buf.writeInt(a.colour());
            buf.writeVarInt(a.durability());
            buf.writeBoolean(a.available());
            buf.writeDouble(a.push());
            buf.writeVarInt(a.ingredients().size());
            for (Need need : a.ingredients()) need.write(buf);
        }
        buf.writeVarInt(turrets.size());
        for (TurretPattern t : turrets.values()) {
            buf.writeResourceLocation(t.id());
            for (Stat s : Stat.values()) buf.writeDouble(t.base().get(s));
            buf.writeByte(t.barrels());
            buf.writeDouble(t.damageCap());
            buf.writeDouble(t.rangeCap());
            buf.writeVarInt(t.toughness().size());
            for (double v : t.toughness()) buf.writeDouble(v);
        }
    }

    /** A share as a client may be told it: 0 to 1, and 0 for what is no number. */
    private static double unit(double v) {
        return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v));
    }

    public static WeaponDataPacket decode(FriendlyByteBuf buf) {
        Map<ResourceLocation, WeaponMaterial> materials = new HashMap<>();
        int n = Math.min(MAX_ENTRIES, buf.readVarInt());
        for (int i = 0; i < n; i++) {
            ResourceLocation id = buf.readResourceLocation(), tag = buf.readResourceLocation();
            int band = buf.readByte(), colour = buf.readInt();
            Set<PartKind> kinds = kindsFromMask(buf.readVarInt());
            int mc = Math.min(PartKind.values().length, buf.readVarInt());
            Map<PartKind, Modifiers> mods = new EnumMap<>(PartKind.class);
            for (int j = 0; j < mc; j++) {
                PartKind k = PartKind.values()[Math.min(PartKind.values().length - 1, Math.max(0, buf.readByte()))];
                mods.put(k, readModifiers(buf));
            }
            String trait = buf.readUtf(64);
            materials.put(id, new WeaponMaterial(id, tag, Math.max(1, Math.min(5, band)), colour, kinds, mods, trait));
        }
        Map<Integer, BandDefaults> bands = new HashMap<>();
        int bn = Math.min(16, buf.readVarInt());
        for (int i = 0; i < bn; i++) {
            int band = buf.readByte();
            int kc = Math.min(PartKind.values().length, buf.readVarInt());
            Map<PartKind, Modifiers> byKind = new EnumMap<>(PartKind.class);
            for (int j = 0; j < kc; j++) {
                PartKind k = PartKind.values()[Math.min(PartKind.values().length - 1, Math.max(0, buf.readByte()))];
                byKind.put(k, readModifiers(buf));
            }
            bands.put(band, new BandDefaults(band, byKind, readModifiers(buf)));
        }
        Map<ResourceLocation, PartType> types = new HashMap<>();
        int tn = Math.min(MAX_ENTRIES, buf.readVarInt());
        for (int i = 0; i < tn; i++) {
            ResourceLocation id = buf.readResourceLocation();
            PartKind k = PartKind.values()[Math.min(PartKind.values().length - 1, Math.max(0, buf.readByte()))];
            Modifiers m = readModifiers(buf);
            int cc = Math.min(256, buf.readVarInt());
            Set<ResourceLocation> classes = new HashSet<>();
            for (int j = 0; j < cc; j++) classes.add(buf.readResourceLocation());
            boolean energy = buf.readBoolean();
            int cost = Math.max(1, Math.min(Need.MAX_COUNT, buf.readVarInt()));
            int more = Math.max(0, Math.min(Pattern.MAX_THROUGH, buf.readByte()));
            double disrupt = buf.readDouble();
            TurretTraits turret = buf.readBoolean() ? readTraits(buf) : null;
            Need extra = buf.readBoolean() ? Need.read(buf) : null;
            if ((turret != null) != k.turret()) continue; // a bad packet's part is left out, never a throw on the client
            types.put(id, new PartType(id, k, m, classes, energy ? PartType.ENERGY : PartType.ROUNDS, cost, more, disrupt >= 0 && disrupt <= Pattern.Pulse.MAX_DISRUPT ? disrupt : 0, turret, extra));
        }
        Map<ResourceLocation, Pattern> patterns = new HashMap<>();
        int pn = Math.min(MAX_ENTRIES, buf.readVarInt());
        for (int i = 0; i < pn; i++) {
            ResourceLocation id = buf.readResourceLocation();
            WeaponKind kind = WeaponKind.values()[Math.min(WeaponKind.values().length - 1, Math.max(0, buf.readByte()))];
            int sc = Math.min(PartKind.values().length, buf.readVarInt());
            java.util.List<PartKind> slots = new java.util.ArrayList<>();
            for (int j = 0; j < sc; j++) {
                PartKind k = PartKind.values()[Math.min(PartKind.values().length - 1, Math.max(0, buf.readByte()))];
                boolean shared = (k == PartKind.WARHEAD && slots.contains(PartKind.OPTIC)) || (k == PartKind.OPTIC && slots.contains(PartKind.WARHEAD)); // one slot holds either
                if (k != PartKind.CORE && !slots.contains(k) && !shared) slots.add(k);
            }
            Sheet base = new Sheet();
            for (Stat s : Stat.values()) base.set(s, buf.readDouble());
            Need signature = buf.readBoolean() ? Need.read(buf) : null;
            double shotHeat = buf.readDouble();
            double shotWear = buf.readDouble();
            double hipSpread = buf.readDouble();
            boolean automatic = buf.readBoolean();
            int muzzles = Math.max(1, Math.min(4, buf.readByte()));
            double growth = buf.readDouble();
            ResourceLocation round = buf.readBoolean() ? buf.readResourceLocation() : null;
            int through = Math.max(0, Math.min(Pattern.MAX_THROUGH, buf.readByte()));
            double passLoss = unit(buf.readDouble()), earlyShot = unit(buf.readDouble());
            double shove = unit(buf.readDouble() / Pattern.MAX_SHOVE) * Pattern.MAX_SHOVE, kick = unit(buf.readDouble() / Pattern.MAX_SHOVE) * Pattern.MAX_SHOVE;
            boolean noSprint = buf.readBoolean();
            ResourceLocation damageType = buf.readBoolean() ? buf.readResourceLocation() : null;
            double stockRounds = unit(buf.readDouble() / 16) * 16;
            boolean shoulder = buf.readBoolean();
            double damageCap = buf.readDouble();
            if (!(damageCap >= 0 && damageCap <= 1_000_000)) damageCap = 0;
            boolean chargeInWait = buf.readBoolean();
            // a bad figure gives no pulse or no overheat of its own, never a throw on the client
            Pattern.Pulse pulse = null;
            if (buf.readBoolean()) {
                double energy = buf.readDouble(), pulseGrowth = buf.readDouble(), disruptCap = buf.readDouble(), drainCap = buf.readDouble();
                if (energy >= 1 && energy <= 64 && pulseGrowth >= 0 && pulseGrowth <= 1 && disruptCap >= 0 && disruptCap <= Pattern.Pulse.MAX_DISRUPT && drainCap >= 0 && drainCap <= 100) pulse = new Pattern.Pulse(energy, pulseGrowth, disruptCap, drainCap);
            }
            Pattern.Overheat overheat = null;
            if (buf.readBoolean()) {
                double cool = buf.readDouble();
                int lock = buf.readVarInt(), wear = buf.readVarInt();
                if (cool >= 0.1 && cool <= 600 && lock >= 1 && lock <= Pattern.Overheat.MAX_LOCK_TICKS && wear >= 0 && wear <= 1000) overheat = new Pattern.Overheat(cool, lock, wear);
            }
            boolean slung = buf.readBoolean();
            Pattern.Blast blast = null;
            if (buf.readBoolean()) {
                java.util.List<Double> radius = new java.util.ArrayList<>();
                for (int r = 0; r < com.mrgregles.bsp_weapons.parts.Rarity.values().length; r++) radius.add(buf.readDouble());
                if (radius.stream().allMatch(r -> r >= 0 && r <= Pattern.Blast.MAX_RADIUS)) blast = new Pattern.Blast(radius);
            }
            boolean roundsOnly = buf.readBoolean();
            patterns.put(id, new Pattern(id, kind, slots, base, signature, Double.isNaN(shotHeat) ? 0 : Math.max(0, Math.min(1000, shotHeat)),
                    Double.isNaN(shotWear) ? 0 : Math.max(0, Math.min(100, shotWear)),
                    Double.isNaN(hipSpread) ? 1 : Math.max(1, Math.min(100, hipSpread)), automatic, muzzles,
                    growth > 0 && growth <= 1 ? growth : 1, round, through, passLoss, earlyShot, shove, kick, noSprint, damageType, stockRounds, shoulder, damageCap, chargeInWait, pulse, overheat, slung, blast, roundsOnly));
        }
        Map<ResourceLocation, Catalyst> catalysts = new HashMap<>();
        int cn = Math.min(MAX_ENTRIES, buf.readVarInt());
        for (int i = 0; i < cn; i++) {
            ResourceLocation id = buf.readResourceLocation();
            String ingredient = buf.readUtf(128);
            int[] odds = new int[Rarity.values().length];
            for (int j = 0; j < odds.length; j++) odds[j] = Math.max(0, buf.readVarInt());
            int colour = buf.readInt();
            try {
                catalysts.put(id, new Catalyst(id, ingredient, odds, colour));
            } catch (IllegalArgumentException ignored) {
                // odds of all zero in a bad packet: skip the catalyst
            }
        }
        Map<ResourceLocation, Augment> augments = new HashMap<>();
        int an = Math.min(MAX_ENTRIES, buf.readVarInt());
        for (int i = 0; i < an; i++) {
            ResourceLocation id = buf.readResourceLocation();
            Modifiers m = readModifiers(buf);
            int mask = buf.readByte();
            Set<WeaponKind> kinds = EnumSet.noneOf(WeaponKind.class);
            for (WeaponKind k : WeaponKind.values()) if ((mask & (1 << k.ordinal())) != 0) kinds.add(k);
            int cc = Math.min(256, buf.readVarInt());
            Set<ResourceLocation> classes = new HashSet<>();
            for (int j = 0; j < cc; j++) classes.add(buf.readResourceLocation());
            int colour = buf.readInt();
            int durability = Math.max(1, Math.min(255, buf.readVarInt()));
            boolean available = buf.readBoolean();
            double push = Math.max(0, Math.min(64, buf.readDouble()));
            int ic = Math.min(Augment.MAX_INGREDIENTS, buf.readVarInt());
            java.util.List<Need> ingredients = new java.util.ArrayList<>();
            for (int j = 0; j < ic; j++) ingredients.add(Need.read(buf));
            augments.put(id, new Augment(id, m, kinds, classes, colour, durability, available, push, ingredients));
        }
        Map<ResourceLocation, TurretPattern> turrets = new HashMap<>();
        int un = Math.min(MAX_ENTRIES, buf.readVarInt());
        for (int i = 0; i < un; i++) {
            ResourceLocation id = buf.readResourceLocation();
            Sheet base = new Sheet();
            for (Stat s : Stat.values()) base.set(s, buf.readDouble());
            int barrels = buf.readByte();
            double damageCap = buf.readDouble(), rangeCap = buf.readDouble();
            int tiers = Math.min(16, buf.readVarInt());
            java.util.List<Double> toughness = new java.util.ArrayList<>();
            for (int j = 0; j < tiers; j++) toughness.add(buf.readDouble());
            try {
                turrets.put(id, new TurretPattern(id, base, barrels, damageCap, rangeCap, toughness));
            } catch (IllegalArgumentException ignored) {
                // figures no server file could hold: skip the turret
            }
        }
        return new WeaponDataPacket(materials, bands, types, patterns, catalysts, augments, turrets);
    }

    private static TurretTraits readTraits(FriendlyByteBuf buf) {
        int weight = upTo(buf, TurretTraits.MAX_WEIGHT), carries = upTo(buf, TurretTraits.MAX_WEIGHT), energy = upTo(buf, TurretTraits.MAX_ENERGY), rounds = upTo(buf, TurretTraits.MAX_ROUNDS);
        int uses = Math.max(1, upTo(buf, TurretTraits.MAX_USES)), arc = upTo(buf, TurretTraits.FULL_ARC);
        boolean circle = buf.readBoolean();
        int pellets = Math.max(1, upTo(buf, TurretTraits.MAX_PELLETS));
        Set<ResourceLocation> chassis = new HashSet<>();
        int n = Math.min(256, buf.readVarInt());
        for (int i = 0; i < n; i++) chassis.add(buf.readResourceLocation());
        String with = buf.readUtf(16);
        double slows = buf.readDouble();
        boolean held = buf.readBoolean();
        if (!with.equals(PartType.ENERGY) && !with.equals(PartType.ROUNDS)) with = "";
        return new TurretTraits(weight, carries, chassis, energy, rounds, uses, arc, circle, pellets, with, slows >= 0 && slows <= TurretTraits.MAX_SLOWS ? slows : 0, held);
    }

    private static int upTo(FriendlyByteBuf buf, int most) {
        return Math.max(0, Math.min(most, buf.readVarInt()));
    }

    static void writeModifiers(FriendlyByteBuf buf, Modifiers m) {
        buf.writeVarInt(m.changes().size());
        for (Map.Entry<Stat, double[]> e : m.changes().entrySet()) {
            buf.writeByte(e.getKey().ordinal());
            buf.writeDouble(e.getValue()[0]);
            buf.writeDouble(e.getValue()[1]);
        }
    }

    static Modifiers readModifiers(FriendlyByteBuf buf) {
        Modifiers m = new Modifiers();
        int n = Math.min(Stat.values().length, buf.readVarInt());
        for (int i = 0; i < n; i++) {
            Stat s = Stat.values()[Math.min(Stat.values().length - 1, Math.max(0, buf.readByte()))];
            m.flat(s, buf.readDouble()).percent(s, buf.readDouble());
        }
        return m;
    }

    static int kindsMask(Set<PartKind> kinds) {
        int mask = 0;
        for (PartKind k : kinds) mask |= 1 << k.ordinal();
        return mask;
    }

    static Set<PartKind> kindsFromMask(int mask) {
        Set<PartKind> kinds = EnumSet.noneOf(PartKind.class);
        for (PartKind k : PartKind.values()) if ((mask & (1 << k.ordinal())) != 0) kinds.add(k);
        return kinds;
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> WeaponData.acceptSync(materials, bands, partTypes, patterns, catalysts, augments, turrets));
        ctx.get().setPacketHandled(true);
    }
}
