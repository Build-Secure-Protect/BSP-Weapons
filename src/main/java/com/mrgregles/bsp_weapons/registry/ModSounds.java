package com.mrgregles.bsp_weapons.registry;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The machines' and the weapons' sounds (D168, D173). Each is the mod's own event with its own subtitle; which sample it
 * plays, how loud and at what pitch is in sounds.json (tools/gen_sounds.py).
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, BspWeapons.MODID);
    /** The Assembler's arms start on an operation. */
    public static final RegistryObject<SoundEvent> ASSEMBLER_WORK = sound("assembler_work");
    /** A tip of the Assembler's arms touches the work, with its sparks. */
    public static final RegistryObject<SoundEvent> ASSEMBLER_WELD = sound("assembler_weld");
    /** The Enhancer's ring starts on an operation. */
    public static final RegistryObject<SoundEvent> ENHANCER_WORK = sound("enhancer_work");
    /** The piece flying into the weapon in the Enhancer reaches it, with its sparks. */
    public static final RegistryObject<SoundEvent> ENHANCER_LAND = sound("enhancer_land");
    /** The Fabricator starts a job. */
    public static final RegistryObject<SoundEvent> FABRICATOR_START = sound("fabricator_start");
    /** The Fabricator's product reaches OUT. */
    public static final RegistryObject<SoundEvent> FABRICATOR_DONE = sound("fabricator_done");
    /** The card punched at the bottom of WRITE's dip (R7). */
    public static final RegistryObject<SoundEvent> FABRICATOR_PUNCH = sound("fabricator_punch");
    /** A weapon's shot, at the shooter. */
    public static final RegistryObject<SoundEvent> WEAPON_FIRE = sound("weapon_fire");
    /** A weapon's heat reaches its capacity and it locks. */
    public static final RegistryObject<SoundEvent> WEAPON_OVERHEAT = sound("weapon_overheat");
    /** A weapon that charges before it fires starts to (D206, D211). */
    public static final RegistryObject<SoundEvent> WEAPON_CHARGE = sound("weapon_charge");
    /** The charge is complete: heard by the one holding the weapon only (D245). */
    public static final RegistryObject<SoundEvent> WEAPON_READY = sound("weapon_ready");
    /** An Arc Grenade's tab flips as it leaves the hand (D479). */
    public static final RegistryObject<SoundEvent> GRENADE_ARM = sound("grenade_arm");
    /** A thrown Arc Grenade beeps as it blinks, higher as its fuse runs (D456, D479): heard within sixteen blocks. */
    public static final RegistryObject<SoundEvent> GRENADE_BEEP = sound("grenade_beep");
    /** An EMP burst: the Arc Grenade's and the Arc Disruptor's ball's (D479, D481). */
    public static final RegistryObject<SoundEvent> EMP_BURST = sound("emp_burst");
    /** The Plasma Grenade (D678): a whine that rises with its fuse and its pool's crackle, both heard within sixteen blocks, and the burst's deep thump, heard to 64. */
    public static final RegistryObject<SoundEvent> PLASMA_WHINE = sound("plasma_whine");
    public static final RegistryObject<SoundEvent> PLASMA_BURST = sound("plasma_burst", 64);
    public static final RegistryObject<SoundEvent> PLASMA_CRACKLE = sound("plasma_crackle");
    /** The Siege Launcher (D549): a thump at launch heard to 48 blocks, a whistle in flight within 32, a boom at the burst to 96, a click and a clunk for each rocket a reload takes in. */
    public static final RegistryObject<SoundEvent> LAUNCHER_FIRE = sound("launcher_fire", 48);
    public static final RegistryObject<SoundEvent> ROCKET_WHISTLE = sound("rocket_whistle", 32);
    public static final RegistryObject<SoundEvent> BLAST_BOOM = sound("blast_boom", 96);
    public static final RegistryObject<SoundEvent> LAUNCHER_CLICK = sound("launcher_click");
    public static final RegistryObject<SoundEvent> LAUNCHER_CLUNK = sound("launcher_clunk");

    /** The turrets (D793). Their shots, motor and chirp are played by each client ({@code client/TurretNoise}); the rest by the server. */
    public static final RegistryObject<SoundEvent> TURRET_LASER = sound("turret_laser", 48);
    public static final RegistryObject<SoundEvent> TURRET_CANNON = sound("turret_cannon", 48);
    public static final RegistryObject<SoundEvent> TURRET_BORE = sound("turret_bore", 64);
    public static final RegistryObject<SoundEvent> TURRET_TURN = sound("turret_turn");
    public static final RegistryObject<SoundEvent> TURRET_FOUND = sound("turret_found", 24);
    public static final RegistryObject<SoundEvent> TURRET_POWER_DOWN = sound("turret_power_down");
    public static final RegistryObject<SoundEvent> TURRET_POWER_UP = sound("turret_power_up");
    public static final RegistryObject<SoundEvent> TURRET_SHIELD_HIT = sound("turret_shield_hit");
    public static final RegistryObject<SoundEvent> TURRET_SHIELD_BREAK = sound("turret_shield_break");
    public static final RegistryObject<SoundEvent> TURRET_HIT = sound("turret_hit");
    public static final RegistryObject<SoundEvent> TURRET_WRECK = sound("turret_wreck", 48);
    public static final RegistryObject<SoundEvent> TURRET_OVERHEAT = sound("turret_overheat");
    public static final RegistryObject<SoundEvent> TURRET_WRENCH = sound("turret_wrench");

    /** The Component Factory: its shutter as the Second Line goes in or out, and its welders, played by each client for one factory at a time. */
    public static final RegistryObject<SoundEvent> FACTORY_SHUTTER = sound("factory_shutter");
    public static final RegistryObject<SoundEvent> FACTORY_WELD = sound("factory_weld");

    /** The Turret Controller Hub (D856): its pictures opening and closing, its controls taken, the next turret, a volley begun, an order, an upgrade in or out, and its hum, which each client plays for the nearest one. */
    public static final RegistryObject<SoundEvent> HUB_ON = sound("hub_on");
    public static final RegistryObject<SoundEvent> HUB_OFF = sound("hub_off");
    public static final RegistryObject<SoundEvent> HUB_TAKE = sound("hub_take");
    public static final RegistryObject<SoundEvent> HUB_NEXT = sound("hub_next");
    public static final RegistryObject<SoundEvent> HUB_VOLLEY = sound("hub_volley");
    public static final RegistryObject<SoundEvent> HUB_ORDER = sound("hub_order");
    public static final RegistryObject<SoundEvent> HUB_FIT = sound("hub_fit");
    public static final RegistryObject<SoundEvent> HUB_HUM = sound("hub_hum", 4);

    /**
     * A Siege turret (D919 to D922): its shot, heard as far as it shoots and duller from further off; its round in the air and where it lands;
     * the next one brought up; its beam as it lights, burns and goes out, or is too hot; and its legs, house and barrels as it unfolds or
     * folds up. All but the landing are played by each client ({@code client/TurretNoise}, {@code client/SiegeNoise}), for the nearest few.
     */
    public static final RegistryObject<SoundEvent> SIEGE_FIRE = sound("siege_fire", 128), SIEGE_FIRE_FAR = sound("siege_fire_far", 128), SIEGE_LAND = sound("siege_land", 96), SIEGE_WHISTLE = sound("siege_whistle", 32);
    public static final RegistryObject<SoundEvent> SIEGE_LOAD = sound("siege_load"), SIEGE_BEAM_LIGHT = sound("siege_beam_light", 48), SIEGE_BEAM = sound("siege_beam", 48), SIEGE_BEAM_OUT = sound("siege_beam_out", 48), SIEGE_OVERHEAT = sound("siege_overheat", 48);
    public static final RegistryObject<SoundEvent> SIEGE_GROAN = sound("siege_groan", 32), SIEGE_STAMP = sound("siege_stamp", 32), SIEGE_LOCK = sound("siege_lock", 32);
    /** A hidden turret base (D878, D879): its doors, its lift and an upgrade going in or out, heard within sixteen blocks. Each client plays the doors and the lift for the nearest few ({@code client/HiddenBaseNoise}). */
    public static final RegistryObject<SoundEvent> HIDDEN_UNLATCH = sound("hidden_unlatch");
    public static final RegistryObject<SoundEvent> HIDDEN_SLIDE = sound("hidden_slide");
    public static final RegistryObject<SoundEvent> HIDDEN_LIFT = sound("hidden_lift");
    public static final RegistryObject<SoundEvent> HIDDEN_LOCK = sound("hidden_lock");
    public static final RegistryObject<SoundEvent> HIDDEN_LAND = sound("hidden_land");
    public static final RegistryObject<SoundEvent> HIDDEN_FIT = sound("hidden_fit");

    private ModSounds() {
    }

    /** One heard as far as given: the server sends it to every player that near, and the sound's own entry lets a client hear it there. */
    private static RegistryObject<SoundEvent> sound(String name, float range) {
        return SOUNDS.register(name, () -> SoundEvent.createFixedRangeEvent(new ResourceLocation(BspWeapons.MODID, name), range));
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(BspWeapons.MODID, name)));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    /** From the server: every player near the machine hears it. */
    public static void play(Level level, BlockPos pos, RegistryObject<SoundEvent> sound) {
        if (!level.isClientSide) level.playSound(null, pos, sound.get(), SoundSource.BLOCKS, 1, 1);
    }

    /** From the server, at a living thing's eyes: it and every player near it hear it. */
    // the two alarms: four sirens, and the Fold-out Alarm coming out and going in
    public static final RegistryObject<SoundEvent> ALARM_WAIL = sound("alarm_wail"), ALARM_KLAXON = sound("alarm_klaxon"), ALARM_TWO_TONE = sound("alarm_two_tone"), ALARM_BELL = sound("alarm_bell"), ALARM_OPEN = sound("alarm_open"), ALARM_RISE = sound("alarm_rise"), ALARM_SHUT = sound("alarm_shut");

    public static void play(net.minecraft.world.entity.LivingEntity at, RegistryObject<SoundEvent> sound) {
        if (!at.level().isClientSide) at.level().playSound(null, at.getX(), at.getEyeY(), at.getZ(), sound.get(), at.getSoundSource(), 1, 1);
    }

    /** From the server: this player alone hears it. */
    public static void tell(net.minecraft.world.entity.player.Player to, RegistryObject<SoundEvent> sound) {
        if (!to.level().isClientSide) to.playNotifySound(sound.get(), SoundSource.BLOCKS, 1, 1);
    }

    /** On a client, at a point of the machine's look that only this client's clock knows. */
    public static void playHere(Level level, Vec3 at, RegistryObject<SoundEvent> sound) {
        if (level.isClientSide) level.playLocalSound(at.x, at.y, at.z, sound.get(), SoundSource.BLOCKS, 1, 1, false);
    }
}
