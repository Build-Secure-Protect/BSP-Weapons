package com.mrgregles.bsp_weapons;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/** The server config: the multipliers of the layers (D7, D22, D29), the caps, firing, the two powered machines' charges, and engrams in loot. Numbers the owner tunes. */
public final class WeaponsConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> TIER_MULTIPLIERS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> TIER_AUGMENT_SLOTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> RARITY_WEAPON_MULTIPLIERS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> RARITY_PART_MULTIPLIERS;
    public static final ForgeConfigSpec.BooleanValue S_EXTRA_AUGMENT_SLOT;
    public static final ForgeConfigSpec.DoubleValue PIERCING_CAP;
    public static final ForgeConfigSpec.DoubleValue RANGE_CAP;
    public static final ForgeConfigSpec.DoubleValue GLINT_RANGE, GLINT_ANGLE, SLUG_SPEED, BLOCK_DAMAGE_FACTOR;
    public static final ForgeConfigSpec.BooleanValue BLOCK_DAMAGE;
    public static final ForgeConfigSpec.IntValue BLOCK_DAMAGE_SECONDS;
    public static final ForgeConfigSpec.DoubleValue SHOT_HEAT, HEAT_COOL_SECONDS, BOLT_SPEED, PUSH_SCALE;
    public static final ForgeConfigSpec.DoubleValue EMP_SAFE_SECONDS, EMP_SHOCK_SECONDS, EMP_SHOCK_DAMAGE, EMP_GROUND_SECONDS, EMP_MACHINE_SECONDS, EMP_BATTERY_SHARE;
    public static final ForgeConfigSpec.IntValue OVERHEAT_LOCK_TICKS, OVERHEAT_DURABILITY, WEAR_PER_SHOT, ENERGY_PER_SHOT;
    public static final ForgeConfigSpec.BooleanValue ASSEMBLED_FULL;
    public static ForgeConfigSpec.BooleanValue BLOCK_DAMAGE_MINING_RULES;
    public static ForgeConfigSpec.DoubleValue WEAKNESS_SHOT_DAMAGE, DAMAGE_POWER_SHARE;
    public static final ForgeConfigSpec.IntValue ENHANCER_CAPACITY, ENHANCER_MAX_RECEIVE, FIT_CHARGE, UPGRADE_CHARGE, REPAIR_CHARGE;
    public static final ForgeConfigSpec.DoubleValue REPAIR_SHARE;
    public static final ForgeConfigSpec.IntValue FABRICATOR_CAPACITY, FABRICATOR_MAX_RECEIVE, PART_CHARGE, CHIP_CHARGE, ENGRAM_CHARGE, CORE_CHARGE_PER_TIER, CATALYST_CHARGE, ROUND_CHARGE, OTHER_CHARGE, FABRICATE_TICKS;
    public static final ForgeConfigSpec.IntValue TURRET_ASSEMBLER_CAPACITY, TURRET_ASSEMBLER_MAX_RECEIVE, TURRET_CHARGE_PER_PART, TURRET_TICKS_PER_PART;
    public static final ForgeConfigSpec.IntValue FACTORY_CAPACITY, FACTORY_MAX_RECEIVE;
    public static final ForgeConfigSpec.IntValue HUB_CAPACITY, HUB_MAX_RECEIVE, HUB_CHARGE, HUB_WIRELESS_CHARGE, HUB_TURRETS, HUB_CABLE_REACH, HUB_WIRELESS_REACH, HUB_RADIUS_REACH;
    public static final ForgeConfigSpec.IntValue ALARM_CAPACITY, ALARM_MAX_RECEIVE, ALARM_CHARGE, ALARM_SOUND_CHARGE, ALARM_STAYS, ALARM_SILENCE, ALARM_TURRETS, ALARM_CABLE_REACH;
    /** A Component Factory's ticks and charge a job with no, one and two Speed Upgrades. */
    public static final ForgeConfigSpec.IntValue[] COMPONENT_TICKS = new ForgeConfigSpec.IntValue[3], COMPONENT_CHARGE = new ForgeConfigSpec.IntValue[3];
    public static final ForgeConfigSpec.IntValue TURRET_BASE_CAPACITY, TURRET_BASE_MAX_RECEIVE, TURRET_IDLE_CHARGE, TURRET_HEAT_TICKS, TURRET_COOL_TICKS, TURRET_LOCK_TICKS, TURRET_LINK_RANGE, TURRETS_PER_TOTEM, TURRET_UNSEEN_RANGE, TURRET_FIGHT_TICKS, TURRET_SHIELD_WAIT, TURRET_SHIELD_FILL, TURRET_SHIELD_CHARGE;
    public static final ForgeConfigSpec.DoubleValue TURRET_REPAIR_SHARE, TURRET_OVERHEAT_SHARE, TURRET_OTHER_SHOT;
    public static final ForgeConfigSpec.DoubleValue TURRET_HAND_RATE;
    public static final ForgeConfigSpec.IntValue SIEGE_SIGHT, SIEGE_SIGHT_MORE, SIEGE_NEAREST, SIEGE_CAPACITY, SIEGE_MAX_RECEIVE, SIEGE_UNFOLD_TICKS, SIEGE_FOLD_TICKS, SIEGE_SHELLS, SIEGE_SHELL_SECONDS;
    public static final ForgeConfigSpec.DoubleValue SIEGE_WALK;

    public static final ForgeConfigSpec.IntValue DUMMY_QUIET_SECONDS, DUMMIES_PER_CHUNK;
    public static final ForgeConfigSpec.BooleanValue ENGRAM_LOOT;
    public static final ForgeConfigSpec.DoubleValue ENGRAM_CHANCE, RARE_ENGRAM_CHANCE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("sheet");
        TIER_MULTIPLIERS = b.comment("Core tiers I to V: how much the whole sheet improves (lower-is-better stats shrink by the same factor).")
                .defineList("tierMultipliers", List.of(1.0, 1.25, 1.55, 1.9, 2.3), o -> o instanceof Number d && d.doubleValue() > 0);
        TIER_AUGMENT_SLOTS = b.comment("Core tiers I to V: how many augment chips the weapon takes.")
                .defineList("tierAugmentSlots", List.of(1, 1, 2, 2, 3), o -> o instanceof Number i && i.intValue() >= 0 && i.intValue() <= 8);
        RARITY_WEAPON_MULTIPLIERS = b.comment("The weapon's roll, Normal / Rare / Epic / S: how much the finished sheet improves.")
                .defineList("rarityWeaponMultipliers", List.of(1.0, 1.10, 1.20, 1.35), o -> o instanceof Number d && d.doubleValue() > 0);
        RARITY_PART_MULTIPLIERS = b.comment("A part's roll, Normal / Rare / Epic / S: how much of that part's own contribution is kept (1.15 = 115 %).")
                .defineList("rarityPartMultipliers", List.of(1.0, 1.05, 1.10, 1.15), o -> o instanceof Number d && d.doubleValue() > 0);
        S_EXTRA_AUGMENT_SLOT = b.comment("An S-tier weapon gets one augment slot more than its core tier gives.").define("sExtraAugmentSlot", true);
        PIERCING_CAP = b.comment("Armour piercing never goes above this percentage, whatever the parts and chips add.").defineInRange("piercingCap", 75.0, 0.0, 100.0);
        RANGE_CAP = b.comment("No weapon reaches further than this many blocks.").defineInRange("rangeCap", 400.0, 1.0, 1000.0);
        b.pop();
        b.push("firing");
        SHOT_HEAT = b.comment("Heat one shot adds, against the weapon's heat capacity, for a weapon class whose data names no heat of its own.").defineInRange("shotHeat", 12.0, 0.0, 1000.0);
        HEAT_COOL_SECONDS = b.comment("Seconds a weapon takes to cool from its heat capacity to nothing.").defineInRange("heatCoolSeconds", 3.0, 0.1, 600.0);
        OVERHEAT_LOCK_TICKS = b.comment("Ticks a weapon is locked after overheating.").defineInRange("overheatLockTicks", 30, 1, 1200);
        OVERHEAT_DURABILITY = b.comment("Durability an overheat costs, on top of the wear per shot.").defineInRange("overheatDurability", 5, 0, 1000);
        WEAR_PER_SHOT = b.comment("Durability each shot costs, for a weapon class whose data names no wear of its own (Unbreaking applies).").defineInRange("wearPerShot", 1, 0, 100);
        GLINT_RANGE = b.comment("Blocks within which a player looking towards someone who is looking down a scope sees its glint; 0 for no glints.").defineInRange("glintRange", 128.0, 0.0, 256.0);
        GLINT_ANGLE = b.comment("How many degrees off the scoped player the watcher's aim may be and still catch the glint.").defineInRange("glintAngle", 15.0, 0.0, 90.0);
        BOLT_SPEED = b.comment("Blocks a tick an energy weapon's lance travels (D65).").defineInRange("boltSpeed", 2.4, 0.1, 10.0);
        SLUG_SPEED = b.comment("Blocks a tick a projectile weapon's slug travels (D217).").defineInRange("slugSpeed", 6.0, 0.1, 20.0);
        BLOCK_DAMAGE = b.comment("Whether a projectile weapon's hits damage blocks at all (D26).").define("blockDamage", true);
        BLOCK_DAMAGE_FACTOR = b.comment("A block breaks when the block damage it has taken reaches its blast resistance times this (stone and cobblestone have 6, planks 3, obsidian 1200).").defineInRange("blockDamageFactor", 2.0, 0.01, 1000.0);
        BLOCK_DAMAGE_SECONDS = b.comment("Seconds, from the first hit, within which the hits on a block must add up; after that the block is whole again.").defineInRange("blockDamageSeconds", 10, 1, 600);
        BLOCK_DAMAGE_MINING_RULES = b.comment("A shot's block damage is cut by whatever slows that player's mining of that block (BSP-Core's Fortify slows everyone but a totem's own side): true or false.").define("blockDamageMiningRules", true);
        WEAKNESS_SHOT_DAMAGE = b.comment("The share of a shot's Damage each level of Weakness on the shooter takes away (BSP-Core's Ward weakens intruders, levels I to III): 0.2 is a fifth a level; 0 for none.").defineInRange("weaknessShotDamage", 0.2, 0.0, 1.0);
        DAMAGE_POWER_SHARE = b.comment("How much stronger a weapon's shots are for each point of attack damage BSP-Core's Damage power gives their shooter (its damagePerLevel, 0.8 a level, from a totem or a running Wave Emitter in the offhand): 0.0625 is 5 % a level, half again at level X; 0 for none.").defineInRange("damagePowerShare", 0.0625, 0.0, 10.0);
        PUSH_SCALE = b.comment("Multiplies the blocks a chip's push throws the target back (D74; the Knockback chip's data says one block).").defineInRange("pushScale", 1.0, 0.0, 10.0);
        ENERGY_PER_SHOT = b.comment("Forge Energy one shot costs a weapon with an energy cell; its store is Capacity shots' worth (D10).").defineInRange("energyPerShot", 250, 1, 1000000);
        ASSEMBLED_FULL = b.comment("An energy weapon leaves the assembler with a full charge (true) or empty, to be charged first (false). A weapon that loads rounds, or one built with any part that came out of a weapon, always leaves empty (D637).").define("assembledFull", true);
        b.pop();
        b.push("emp");
        EMP_SAFE_SECONDS = b.comment("Seconds after a Disruption ends in which the same player or mob cannot be Disrupted or Shocked again (D381).").defineInRange("safeSeconds", 5.0, 0.0, 600.0);
        EMP_SHOCK_SECONDS = b.comment("Seconds an EMP's hit slows and shocks for (D379); 0 for none.").defineInRange("shockSeconds", 5.0, 0.0, 60.0);
        EMP_GROUND_SECONDS = b.comment("Seconds a Disrupted player's jetpack and powered suit stay off (D379); 0 for none.").defineInRange("groundSeconds", 10.0, 0.0, 60.0);
        EMP_MACHINE_SECONDS = b.comment("Seconds a machine in an EMP's burst is stopped (D398); 0 and no burst touches a block.").defineInRange("machineSeconds", 10.0, 0.0, 60.0);
        EMP_BATTERY_SHARE = b.comment("The share of its energy a block in the tag bsp_weapons:batteries loses to one burst (D407); every other machine loses all of it.").defineInRange("batteryShare", 0.1, 0.0, 1.0);
        EMP_SHOCK_DAMAGE = b.comment("Damage each second of shock deals, before armour (D401): 1 is half a heart; 0 for none.").defineInRange("shockDamage", 1.0, 0.0, 100.0);
        b.pop();
        b.push("enhancer");
        ENHANCER_CAPACITY = b.comment("Forge Energy the Weapon Enhancer stores (D75).").defineInRange("enhancerCapacity", 20000, 1, 100000000);
        ENHANCER_MAX_RECEIVE = b.comment("Forge Energy the Weapon Enhancer takes a tick from a cable or charger.").defineInRange("enhancerMaxReceive", 1000, 1, 100000000);
        FIT_CHARGE = b.comment("Forge Energy a fit, a swap or an EXTRACT burns (D75, D632).").defineInRange("fitCharge", 400, 0, 100000000);
        UPGRADE_CHARGE = b.comment("Forge Energy a Core upgrade burns (D75, D76).").defineInRange("upgradeCharge", 2000, 0, 100000000);
        REPAIR_CHARGE = b.comment("Forge Energy a repair burns (D75, D77).").defineInRange("repairCharge", 1000, 0, 100000000);
        REPAIR_SHARE = b.comment("The share of a weapon's durability one ingot or gem restores (D77).").defineInRange("repairShare", 0.25, 0.01, 1.0);
        b.pop();
        b.push("fabricator");
        FABRICATOR_CAPACITY = b.comment("Forge Energy the Weapon Fabricator stores (D99, D114).").defineInRange("fabricatorCapacity", 20000, 1, 100000000);
        FABRICATOR_MAX_RECEIVE = b.comment("Forge Energy the Weapon Fabricator takes a tick from a cable or charger.").defineInRange("fabricatorMaxReceive", 1000, 1, 100000000);
        PART_CHARGE = b.comment("Forge Energy a part draws when its job starts.").defineInRange("partCharge", 800, 0, 100000000);
        CHIP_CHARGE = b.comment("Forge Energy an augment chip draws.").defineInRange("chipCharge", 1200, 0, 100000000);
        ENGRAM_CHARGE = b.comment("Forge Energy an engram draws.").defineInRange("engramCharge", 2000, 0, 100000000);
        CORE_CHARGE_PER_TIER = b.comment("Forge Energy a Weapon Core draws for each of its tiers (Tier III: three times this).").defineInRange("coreChargePerTier", 500, 0, 100000000);
        CATALYST_CHARGE = b.comment("Forge Energy a catalyst draws.").defineInRange("catalystCharge", 200, 0, 100000000);
        ROUND_CHARGE = b.comment("Forge Energy a batch of rounds draws.").defineInRange("roundCharge", 100, 0, 100000000);
        OTHER_CHARGE = b.comment("Forge Energy a fabricating recipe of any other kind draws.").defineInRange("otherCharge", 1000, 0, 100000000);
        FABRICATE_TICKS = b.comment("Ticks every job takes from its start to the product reaching OUT (D99: about four seconds).").defineInRange("fabricateTicks", 80, 1, 72000);
        b.pop();
        b.push("turretAssembler");
        TURRET_ASSEMBLER_CAPACITY = b.comment("Forge Energy the Turret Assembler stores.").defineInRange("turretAssemblerCapacity", 20000, 1, 100000000);
        TURRET_ASSEMBLER_MAX_RECEIVE = b.comment("Forge Energy the Turret Assembler takes a tick from a cable or charger.").defineInRange("turretAssemblerMaxReceive", 1000, 1, 100000000);
        TURRET_CHARGE_PER_PART = b.comment("Forge Energy a build draws for each part as it starts; taking a turret apart draws none. A turret has up to ten parts, so ten times this must fit in the store.").defineInRange("turretChargePerPart", 1000, 0, 100000000);
        TURRET_TICKS_PER_PART = b.comment("Ticks the Turret Assembler's arms work on each part of a turret, building it or taking it apart.").defineInRange("turretTicksPerPart", 32, 1, 1200);
        b.pop();
        b.push("componentFactory");
        FACTORY_CAPACITY = b.comment("Forge Energy a Component Factory stores.").defineInRange("factoryCapacity", 20000, 1, 100000000);
        FACTORY_MAX_RECEIVE = b.comment("Forge Energy a Component Factory takes a tick from cables and chargers.").defineInRange("factoryMaxReceive", 1000, 1, 100000000);
        String[] speeds = {"no Speed Upgrade", "one Speed Upgrade", "two Speed Upgrades"}, keys = {"", "OneSpeed", "TwoSpeeds"};
        int[] ticks = {200, 140, 100}, charges = {1000, 1500, 2000};
        for (int i = 0; i < speeds.length; i++) {
            COMPONENT_TICKS[i] = b.comment("Ticks a job takes in a Component Factory with " + speeds[i] + ".").defineInRange("componentTicks" + keys[i], ticks[i], 1, 72000);
            COMPONENT_CHARGE[i] = b.comment("Forge Energy such a job draws as it starts; it must fit in the store.").defineInRange("componentCharge" + keys[i], charges[i], 0, 100000000);
        }
        b.pop();
        b.push("turretBase");
        TURRET_BASE_CAPACITY = b.comment("Forge Energy a turret's base stores.").defineInRange("turretBaseCapacity", 100000, 1, 100000000);
        TURRET_BASE_MAX_RECEIVE = b.comment("Forge Energy a turret's base takes a tick from cables and chargers.").defineInRange("turretBaseMaxReceive", 2000, 1, 100000000);
        TURRET_IDLE_CHARGE = b.comment("Forge Energy a turret standing on its base draws a tick while it does not fire. An empty base draws none.").defineInRange("turretIdleCharge", 10, 0, 1000000);
        TURRET_HAND_RATE = b.comment("How much faster than its own rate a turret fires in a player's hands (1.25 = a quarter faster).").defineInRange("turretHandRate", 1.25, 0.1, 10.0);
        TURRET_HEAT_TICKS = b.comment("Ticks of steady fire by hand that overheat a cold turret.").defineInRange("turretHeatTicks", 200, 1, 72000);
        TURRET_COOL_TICKS = b.comment("Ticks a turret takes to cool from its hottest once it stops firing.").defineInRange("turretCoolTicks", 100, 1, 72000);
        TURRET_LOCK_TICKS = b.comment("Ticks an overheated turret neither turns nor fires.").defineInRange("turretLockTicks", 100, 1, 12000);
        TURRET_LINK_RANGE = b.comment("How far from a turret's base, in blocks along each axis, its AI block and the cable between them may be.").defineInRange("turretLinkRange", 5, 1, 7);
        TURRETS_PER_TOTEM = b.comment("How many turrets with an AI block may shoot someone who is close enough to a totem to steal it.").defineInRange("turretsPerTotem", 3, 0, 100);
        TURRET_UNSEEN_RANGE = b.comment("How close an invisible player may come to a turret before its AI sees them, in blocks.").defineInRange("turretUnseenRange", 5, 0, 256);
        TURRET_FIGHT_TICKS = b.comment("Ticks after a hit before a turret may be repaired or taken off its base.").defineInRange("turretFightTicks", 200, 0, 72000);
        TURRET_REPAIR_SHARE = b.comment("The share of a turret's whole health one ingot of its chassis's metal restores.").defineInRange("turretRepairShare", 0.25, 0.01, 1.0);
        TURRET_OVERHEAT_SHARE = b.comment("The share of its whole health a turret loses when a player overheats it; never the last of it.").defineInRange("turretOverheatShare", 0.05, 0.0, 1.0);
        TURRET_OTHER_SHOT = b.comment("What a shot of another mod that is no arrow does to a turret, before its armour.").defineInRange("turretOtherShot", 5.0, 0.0, 10000.0);
        TURRET_SHIELD_WAIT = b.comment("Ticks without a hit before a turret's shield starts to fill again.").defineInRange("turretShieldWait", 160, 0, 72000);
        TURRET_SHIELD_FILL = b.comment("Ticks an empty shield takes to fill.").defineInRange("turretShieldFill", 200, 10, 72000);
        TURRET_SHIELD_CHARGE = b.comment("Forge Energy each point of a shield draws from the base as it fills.").defineInRange("turretShieldCharge", 50, 0, 1000000);
        b.pop();
        b.push("siegeTurret");
        SIEGE_SIGHT = b.comment("Blocks within which a Siege turret finds someone to shoot by itself.").defineInRange("siegeSight", 64, 1, 128);
        SIEGE_SIGHT_MORE = b.comment("Blocks a Rangefinder adds to that.").defineInRange("siegeSightRangefinder", 16, 0, 128);
        SIEGE_NEAREST = b.comment("A Siege turret shoots by itself at nobody nearer than this many blocks.").defineInRange("siegeNearest", 16, 0, 128);
        SIEGE_CAPACITY = b.comment("Forge Energy a Siege turret stores.").defineInRange("siegeCapacity", 500000, 1, 100000000);
        SIEGE_MAX_RECEIVE = b.comment("Forge Energy a Siege turret takes a tick from cables and chargers.").defineInRange("siegeMaxReceive", 5000, 1, 100000000);
        SIEGE_UNFOLD_TICKS = b.comment("Ticks a Siege turret takes to unfold once it is set down.").defineInRange("siegeUnfoldTicks", 200, 1, 72000);
        SIEGE_FOLD_TICKS = b.comment("Ticks a Siege turret takes to fold up before it can be carried off.").defineInRange("siegeFoldTicks", 60, 1, 72000);
        SIEGE_SHELLS = b.comment("How many Siege Shells bursting on one spot break a block as hard as obsidian.").defineInRange("siegeShellsToBreak", 6, 1, 1000);
        SIEGE_SHELL_SECONDS = b.comment("Seconds, from the first of them, within which those shells must burst.").defineInRange("siegeShellSeconds", 60, 1, 3600);
        SIEGE_WALK = b.comment("The share of walking speed kept by whoever carries a Siege turret.").defineInRange("siegeWalk", 0.7, 0.1, 1.0);
        b.pop();
        b.push("turretHub");
        HUB_CAPACITY = b.comment("Forge Energy a Turret Controller Hub stores. It pays for a second at a time, which must fit.").defineInRange("hubCapacity", 50000, 1, 100000000);
        HUB_MAX_RECEIVE = b.comment("Forge Energy a Hub takes a tick from cables and chargers.").defineInRange("hubMaxReceive", 1000, 1, 100000000);
        HUB_CHARGE = b.comment("Forge Energy a Hub draws a tick.").defineInRange("hubCharge", 20, 0, 1000000);
        HUB_WIRELESS_CHARGE = b.comment("Forge Energy it draws a tick on top of that for each turret it reaches wirelessly.").defineInRange("hubWirelessCharge", 10, 0, 1000000);
        HUB_TURRETS = b.comment("The most turrets assigned to one Hub.").defineInRange("hubTurrets", 8, 1, 8);
        HUB_CABLE_REACH = b.comment("How far from a Hub, in blocks, its cable and the turrets on it may be.").defineInRange("hubCableReach", 64, 1, 128);
        HUB_WIRELESS_REACH = b.comment("How far from a Hub with a Wireless Upgrade, in blocks, the AI blocks it reaches wirelessly may be.").defineInRange("hubWirelessReach", 32, 1, 256);
        HUB_RADIUS_REACH = b.comment("The blocks each Radius Upgrade adds to that.").defineInRange("hubRadiusReach", 16, 0, 256);
        b.pop();
        b.push("alarm");
        ALARM_CAPACITY = b.comment("Forge Energy an Alarm Beacon or a Fold-out Alarm stores. It pays for a quarter of a second at a time, which must fit.").defineInRange("alarmCapacity", 10000, 1, 100000000);
        ALARM_MAX_RECEIVE = b.comment("Forge Energy an alarm takes a tick from cables and chargers.").defineInRange("alarmMaxReceive", 200, 1, 100000000);
        ALARM_CHARGE = b.comment("Forge Energy an alarm draws a tick while it is quiet or silenced.").defineInRange("alarmCharge", 2, 0, 100000);
        ALARM_SOUND_CHARGE = b.comment("Forge Energy an alarm draws a tick while it sounds.").defineInRange("alarmSoundCharge", 40, 0, 100000);
        ALARM_STAYS = b.comment("Seconds an alarm stays set off after the last sign of trouble.").defineInRange("alarmStays", 10, 1, 600);
        ALARM_SILENCE = b.comment("Seconds a click silences an alarm.").defineInRange("alarmSilence", 300, 1, 3600);
        ALARM_TURRETS = b.comment("The most turrets one alarm is joined to by cable, besides those of a Hub.").defineInRange("alarmTurrets", 8, 1, 64);
        ALARM_CABLE_REACH = b.comment("How far from an alarm, in blocks, its cable and what is joined to it may be.").defineInRange("alarmCableReach", 64, 1, 128);
        b.pop();
        b.push("dummy");
        DUMMY_QUIET_SECONDS = b.comment("Seconds without a hit after which a Test Dummy's burst has ended: its hearts fill, and the next hit starts a fresh count.").defineInRange("quietSeconds", 5, 1, 600);
        DUMMIES_PER_CHUNK = b.comment("Test Dummies that may be placed in one chunk.").defineInRange("perChunk", 8, 0, 256);
        b.pop();
        b.push("loot");
        ENGRAM_LOOT = b.comment("Engrams turn up in chest loot (D32). False: none are added, for a pack that hands them out another way.").define("engramLoot", true);
        ENGRAM_CHANCE = b.comment("The chance that an ordinary loot chest holds an engram (0.03 = three chests in a hundred).").defineInRange("engramChance", 0.03, 0.0, 1.0);
        RARE_ENGRAM_CHANCE = b.comment("The chance that a stronghold, bastion or end city chest holds an engram.").defineInRange("rareEngramChance", 0.12, 0.0, 1.0);
        b.pop();
        SPEC = b.build();
    }

    private WeaponsConfig() {
    }

    private static final List<Double> TIERS_DEFAULT = List.of(1.0, 1.25, 1.55, 1.9, 2.3), WEAPON_ROLL_DEFAULT = List.of(1.0, 1.10, 1.20, 1.35), PART_ROLL_DEFAULT = List.of(1.0, 1.05, 1.10, 1.15);
    private static final List<Integer> SLOTS_DEFAULT = List.of(1, 1, 2, 2, 3);

    /** A list a config edit emptied falls back to its default, so a bad edit never throws on every tooltip and shot. */
    private static <T> List<? extends T> listOr(List<? extends T> l, List<T> fallback) {
        return l == null || l.isEmpty() ? fallback : l;
    }

    public static double tierMultiplier(int tier) {
        List<? extends Double> l = listOr(TIER_MULTIPLIERS.get(), TIERS_DEFAULT);
        return l.get(Math.max(0, Math.min(l.size() - 1, tier - 1)));
    }

    public static int tierAugmentSlots(int tier) {
        List<? extends Integer> l = listOr(TIER_AUGMENT_SLOTS.get(), SLOTS_DEFAULT);
        return l.get(Math.max(0, Math.min(l.size() - 1, tier - 1)));
    }

    public static double rarityWeaponMultiplier(com.mrgregles.bsp_weapons.parts.Rarity r) {
        List<? extends Double> l = listOr(RARITY_WEAPON_MULTIPLIERS.get(), WEAPON_ROLL_DEFAULT);
        return l.get(Math.min(l.size() - 1, r.ordinal()));
    }

    public static double rarityPartMultiplier(com.mrgregles.bsp_weapons.parts.Rarity r) {
        List<? extends Double> l = listOr(RARITY_PART_MULTIPLIERS.get(), PART_ROLL_DEFAULT);
        return l.get(Math.min(l.size() - 1, r.ordinal()));
    }

    public static int tiers() {
        return listOr(TIER_MULTIPLIERS.get(), TIERS_DEFAULT).size();
    }
}
