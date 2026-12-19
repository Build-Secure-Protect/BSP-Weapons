package com.mrgregles.bsp_weapons.parts;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A weapon class (D5, D17): the slots it needs besides the Core, how it hits, and its base sheet. {@code signature} is
 * the material the Weapon Fabricator writes a Blank Engram into a class's Engram with (D102; the Laser Pistol: four
 * Tetrium); a pattern without one has no engram recipe and its engram comes from loot alone. {@code shotHeat} is the heat one
 * shot adds (D195), 0 for the config's; {@code shotWear} is the durability one shot costs (D212), 0 for the config's, and may
 * be a fraction: a third is a point every three shots; {@code hipSpread} is how many times wider the Spread is when the
 * weapon is fired without looking down its scope (D209), 1 for a class that fires the same either way; {@code automatic} classes fire for as long as the button is held (D188);
 * {@code muzzles} is how many barrels its shots leave in turn (D196), a look only; {@code damageGrowth} is the share
 * of the Damage a Core's tier, the parts and the rolls would add that this class takes (D229), 1 for all of it;
 * {@code round} is the item a weapon of this class loads when it loads rounds (D219), none named for the Energy Round;
 * {@code through} is how many living things a slug of this class goes on through, hurting each (D323), 0 for a slug that
 * stops in the first, and {@code passLoss} is the share of its Damage it loses with each one;
 * {@code earlyShot} is the least share of the charge that fires a shot (D322), the shot then being weaker in step, 0 for a
 * class that fires only when fully charged; {@code shove} is the blocks a hit throws its target back (D329);
 * {@code kick} is the blocks a fully charged shot pushes its shooter back (D329); {@code noSprint} classes cannot be
 * sprinted with in hand (D342); {@code damageType} is the kind of damage its shots deal (D331), none named for its
 * kind's own; {@code stockRounds} is the rounds its magazine gains for each band of metal its stock is above the
 * first (D347); {@code shoulder} classes are carried on the shoulder and hang across the back while they are in the
 * hotbar and out of the hands (D339, D345); {@code damageCap} is the most Damage its tier, parts and rolls can
 * give it, before its chips (D361), 0 for no ceiling; {@code chargeInWait} classes may begin their charge during the wait
 * between shots, so that the wait is the whole time from one full shot to the next (D362); {@code pulse} is named by a
 * class whose shot is a ball that bursts (D377), none for a lance or a slug; {@code overheat} by a class with a cooling
 * and an overheat of its own (D406), none for the config's; {@code slung} classes are held in the hands like any
 * weapon and hang across the back while they are in the hotbar and out of the hands (D395). {@code blast} is named by a
 * class whose shot bursts as a blast (D522), none for every other; {@code roundsOnly} classes take only a Cell that holds rounds
 * (D529), every other any Cell.
 */
public record Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                      double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                      double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss,
                      double earlyShot, double shove, double kick, boolean noSprint,
                      @Nullable ResourceLocation damageType, double stockRounds, boolean shoulder,
                      double damageCap, boolean chargeInWait, @Nullable Pulse pulse, @Nullable Overheat overheat, boolean slung,
                      @Nullable Blast blast, boolean roundsOnly) {

    /** Whether a weapon of this class hangs across its carrier's back while it waits in the hotbar: a shoulder class or a slung one. */
    public boolean onBack() {
        return shoulder || slung;
    }

    /**
     * A class whose shot is a ball that bursts where it lands (D377). The burst's reach, the ball's speed, the seconds of
     * Disruption and the share of energy drained are on its sheet ({@code BURST}, {@code SHOT_SPEED}, {@code DISRUPTION},
     * {@code DRAIN}); this says how it spends and grows. {@code energy} is how many ordinary shots' worth of energy one
     * pulse costs (D386); {@code growth} the share of what a Core's tier and the weapon's roll would add that its
     * Disruption and Drain take; {@code disruptCap} and {@code drainCap} the most either reaches before its chips (D382).
     */
    public record Pulse(double energy, double growth, double disruptCap, double drainCap) {
        public static final double MAX_BURST = 8, MAX_SPEED = 3.9, MAX_DISRUPT = 30;

        public Pulse {
            if (Double.isNaN(energy) || energy < 1 || energy > 64) throw new IllegalArgumentException("pulse energy must be 1 to 64, not " + energy);
            if (Double.isNaN(growth) || growth < 0 || growth > 1) throw new IllegalArgumentException("pulse growth must be 0 to 1, not " + growth);
            if (Double.isNaN(disruptCap) || disruptCap < 0 || disruptCap > MAX_DISRUPT) throw new IllegalArgumentException("pulse disrupt_cap must be 0 to " + MAX_DISRUPT + ", not " + disruptCap);
            if (Double.isNaN(drainCap) || drainCap < 0 || drainCap > 100) throw new IllegalArgumentException("pulse drain_cap must be 0 to 100, not " + drainCap);
        }
    }

    /**
     * A class's own cooling and overheat (D406): {@code coolSeconds} the seconds it takes to cool from its heat capacity
     * to nothing; {@code lockTicks} the least ticks an overheat locks it (it stays locked until it has room for another shot, D445); {@code wear} the durability an overheat costs.
     */
    public record Overheat(double coolSeconds, int lockTicks, int wear) {
        public static final int MAX_LOCK_TICKS = 1200;

        public Overheat {
            if (Double.isNaN(coolSeconds) || coolSeconds < 0.1 || coolSeconds > 600) throw new IllegalArgumentException("overheat cool_seconds must be 0.1 to 600, not " + coolSeconds);
            if (lockTicks < 1 || lockTicks > MAX_LOCK_TICKS) throw new IllegalArgumentException("overheat lock_ticks must be 1 to " + MAX_LOCK_TICKS + ", not " + lockTicks);
            if (wear < 0 || wear > 1000) throw new IllegalArgumentException("overheat wear must be 0 to 1000, not " + wear);
        }
    }

    /**
     * A class whose shot bursts as a blast (D522, D539): {@code radius} is the blocks it reaches for each roll, Normal, Rare, Epic and S,
     * before its parts; no part takes it past {@link #MAX_RADIUS}. Its round flies until it has gone its Range (D554), and its Capacity
     * is its pattern's whatever else it has (D552): the drum's chambers.
     */
    public record Blast(List<Double> radius) {
        public static final double MAX_RADIUS = 8;

        public Blast {
            if (radius == null || radius.size() != Rarity.values().length) throw new IllegalArgumentException("blast radius must give one figure for each of the " + Rarity.values().length + " rolls");
            for (Double r : radius) if (r == null || Double.isNaN(r) || r < 0 || r > MAX_RADIUS) throw new IllegalArgumentException("blast radius must be 0 to " + MAX_RADIUS + ", not " + r);
            radius = List.copyOf(radius);
        }

        /** The blocks the blast reaches for a roll, before the parts. */
        public double radius(Rarity roll) {
            return radius.get(roll.ordinal());
        }
    }

    /** A class with no blast, that takes any Cell. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss,
                   double earlyShot, double shove, double kick, boolean noSprint,
                   @Nullable ResourceLocation damageType, double stockRounds, boolean shoulder,
                   double damageCap, boolean chargeInWait, @Nullable Pulse pulse, @Nullable Overheat overheat, boolean slung) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, through, passLoss, earlyShot, shove, kick, noSprint, damageType, stockRounds, shoulder, damageCap, chargeInWait, pulse, overheat, slung, null, false);
    }

    /** A class that does not hang across the back unless it is a shoulder class. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss,
                   double earlyShot, double shove, double kick, boolean noSprint, @Nullable ResourceLocation damageType, double stockRounds, boolean shoulder,
                   double damageCap, boolean chargeInWait, @Nullable Pulse pulse, @Nullable Overheat overheat) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, through, passLoss, earlyShot, shove, kick, noSprint, damageType, stockRounds, shoulder, damageCap, chargeInWait, pulse, overheat, false);
    }

    /** A class that fires a lance or a slug, with the config's cooling and overheat. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss,
                   double earlyShot, double shove, double kick, boolean noSprint, @Nullable ResourceLocation damageType, double stockRounds, boolean shoulder,
                   double damageCap, boolean chargeInWait) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, through, passLoss, earlyShot, shove, kick, noSprint, damageType, stockRounds, shoulder, damageCap, chargeInWait, null, null);
    }

    public Pattern {
        if (slots.contains(PartKind.CORE)) throw new IllegalArgumentException(id + ": the Core is every pattern's first slot and is not listed");
        for (PartKind k : slots) if (slots.indexOf(k) != slots.lastIndexOf(k)) throw new IllegalArgumentException(id + ": slot " + k + " listed twice");
        if (slots.contains(PartKind.OPTIC) && slots.contains(PartKind.WARHEAD)) throw new IllegalArgumentException(id + ": a warhead takes the optic's place, so no class has both");
        slots = List.copyOf(slots);
        if (Double.isNaN(shotHeat) || shotHeat < 0 || shotHeat > 1000) throw new IllegalArgumentException(id + ": shot_heat must be 0 to 1000, not " + shotHeat);
        if (Double.isNaN(shotWear) || shotWear < 0 || shotWear > 100) throw new IllegalArgumentException(id + ": shot_wear must be 0 to 100, not " + shotWear);
        if (Double.isNaN(hipSpread) || hipSpread < 1 || hipSpread > 100) throw new IllegalArgumentException(id + ": hip_spread must be 1 to 100, not " + hipSpread);
        if (Double.isNaN(damageGrowth) || damageGrowth <= 0 || damageGrowth > 1) throw new IllegalArgumentException(id + ": damage_growth must be above 0 and at most 1, not " + damageGrowth);
        if (muzzles < 1 || muzzles > 4) throw new IllegalArgumentException(id + ": muzzles must be 1 to 4, not " + muzzles);
        if (through < 0 || through > MAX_THROUGH) throw new IllegalArgumentException(id + ": passes_through must be 0 to " + MAX_THROUGH + ", not " + through);
        if (Double.isNaN(passLoss) || passLoss < 0 || passLoss > 1) throw new IllegalArgumentException(id + ": pass_loss must be 0 to 1, not " + passLoss);
        if (Double.isNaN(earlyShot) || earlyShot < 0 || earlyShot > 1) throw new IllegalArgumentException(id + ": early_shot must be 0 to 1, not " + earlyShot);
        if (Double.isNaN(shove) || shove < 0 || shove > MAX_SHOVE) throw new IllegalArgumentException(id + ": shove must be 0 to " + MAX_SHOVE + ", not " + shove);
        if (Double.isNaN(kick) || kick < 0 || kick > MAX_SHOVE) throw new IllegalArgumentException(id + ": kick must be 0 to " + MAX_SHOVE + ", not " + kick);
        if (Double.isNaN(stockRounds) || stockRounds < 0 || stockRounds > 16) throw new IllegalArgumentException(id + ": stock_rounds must be 0 to 16, not " + stockRounds);
        if (Double.isNaN(damageCap) || damageCap < 0 || damageCap > 1_000_000) throw new IllegalArgumentException(id + ": damage_cap must be 0 or more, not " + damageCap);
    }

    /** A class with no ceiling on its Damage, whose charge waits for the wait between shots to end. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss,
                   double earlyShot, double shove, double kick, boolean noSprint, @Nullable ResourceLocation damageType, double stockRounds, boolean shoulder) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, through, passLoss, earlyShot, shove, kick, noSprint, damageType, stockRounds, shoulder, 0, false);
    }

    /** A class carried in the hand. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss,
                   double earlyShot, double shove, double kick, boolean noSprint, @Nullable ResourceLocation damageType, double stockRounds) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, through, passLoss, earlyShot, shove, kick, noSprint, damageType, stockRounds, false);
    }

    /** A class that deals its kind's own damage and whose stock adds no rounds. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss,
                   double earlyShot, double shove, double kick, boolean noSprint) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, through, passLoss, earlyShot, shove, kick, noSprint, null, 0, false);
    }

    /** The most blocks a class may throw a target or its own shooter. */
    public static final double MAX_SHOVE = 5;

    /** A class with no early shot, shove or kick, that may be sprinted with. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round, int through, double passLoss) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, through, passLoss, 0, 0, 0, false, null, 0, false);
    }

    /** The most living things any slug goes through: it bounds what one shot can cost the server. */
    public static final int MAX_THROUGH = 8;

    /** A class whose slug stops in the first thing it hits. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                   double damageGrowth, @Nullable ResourceLocation round) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, damageGrowth, round, 0, 0, 0, 0, 0, false, null, 0, false);
    }

    /** A class whose Damage grows as every stat does and that loads the Energy Round. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, 1, null);
    }

    /** A class that fires once a press, with the config's heat and wear a shot, the same spread scoped or not, and one muzzle. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature) {
        this(id, kind, slots, base, signature, 0, 0, 1, false, 1);
    }

    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base) {
        this(id, kind, slots, base, null);
    }
}
