package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.particles.ParticleTypes;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** What a turret's base holds: its owner, eight stacks of Turret Rounds, its charge and the turret set on it. Pipes put rounds in from any side and take none out; cables only fill it. */
public class TurretBaseBlockEntity extends BlockEntity implements MenuProvider, Clearable, Disguising.Sided {
    public static final int RACK = 8;
    /** The operations of the screen's two keys, by packet number. */
    public static final int OP_TURN = 0, OP_LIFT = 1;
    /** The letters of a turret's name at most. */
    public static final int LONGEST_NAME = 12;
    private static final int EVERY = 20;
    private final ItemStackHandler rounds = new ItemStackHandler(RACK) {
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return loads(stack) && !BspCore.isKit(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    /** The rack as a pipe sees it: in, never out. */
    private final IItemHandler piped = new IItemHandler() {
        @Override
        public int getSlots() {
            return rounds.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return rounds.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return rounds.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return rounds.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return rounds.isItemValid(slot, stack);
        }
    };
    private final MachineEnergy energy;
    private LazyOptional<MachineEnergy> energyCap = LazyOptional.of(this::energy);
    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> piped);
    private ItemStack turret = ItemStack.EMPTY;
    /** Whoever placed it; null for one no player placed, which anyone may use. */
    @Nullable
    private UUID owner;
    private String ownerName = "";
    private final TurretGun gun = new TurretGun(this);
    private final TurretMind mind = new TurretMind(this);
    private final TurretHealth health = new TurretHealth(this);
    /** The Hub this turret is assigned to: one alone at a time (WP-19). */
    @Nullable
    private BlockPos hub;
    private String name = "";
    private int lastStep = -1;
    /** Until when a client last heard an EMP holds it. */
    private long stoppedUntil;

    public TurretBaseBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlocks.TURRET_BASE_ENTITY.get(), pos, state);
    }

    /** For a base of another make, which holds and works its turret like this one. */
    protected TurretBaseBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        this(type, pos, state, WeaponsConfig.TURRET_BASE_CAPACITY.get(), WeaponsConfig.TURRET_BASE_MAX_RECEIVE.get());
    }

    /** The same with a store of its own size. */
    protected TurretBaseBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state, int capacity, int receives) {
        super(type, pos, state);
        energy = new MachineEnergy(capacity, receives);
        energy.onChange(this::energyChanged);
    }

    /** Whether this is what its turret fires. */
    boolean loads(ItemStack stack) {
        return stack.is(ModItems.TURRET_ROUND.get());
    }

    /** Whether a turret of this build belongs on it: a Siege turret stands on no base but its own. */
    boolean takes(TurretSpec spec) {
        return !TurretLook.siege(spec);
    }

    /** Whether an AI block, a cable or a Hub can be joined to it. */
    boolean joins() {
        return true;
    }

    /** Whether the turret's shield can fill as it stands. */
    boolean shields() {
        return true;
    }

    public ItemStackHandler rounds() {
        return rounds;
    }

    public MachineEnergy energy() {
        return energy;
    }

    /** The gun of the turret standing here, and who fires it. */
    public TurretGun gun() {
        return gun;
    }

    /** Whether it is a hidden base that comes up, or is up, for someone it senses. */
    public boolean roused() {
        return false;
    }

    /** What works the turret with nobody at its controls, where its base is joined to an AI block. */
    public TurretMind mind() {
        return mind;
    }

    /** What the turret standing here can still take. */
    public TurretHealth health() {
        return health;
    }

    /** Where the Hub is that this turret is assigned to, or null. The Hub alone says whether it still is. */
    @Nullable
    public BlockPos hub() {
        return hub;
    }

    public void assign(@Nullable BlockPos to) {
        if (java.util.Objects.equals(hub, to)) return;
        hub = to == null ? null : to.immutable();
        setChanged();
    }

    /** Whether its Hub has it hold its fire. Only a Hub that commands it at this moment can: one that is dark, gone or cut off keeps no turret quiet. */
    public boolean held() {
        return hub != null && level instanceof ServerLevel server && server.isLoaded(hub) && server.getBlockEntity(hub) instanceof TurretHubBlockEntity it && it.holds(worldPosition);
    }

    /** What its side calls it, or nothing. It is the place's name, and stays when another turret stands here. */
    public String name() {
        return name;
    }

    /** Sets its name to what is left of {@code to}: no colours or signs that move the text, and so many letters at most. */
    public void name(String to) {
        String clean = net.minecraft.SharedConstants.filterText(to).strip().toUpperCase(java.util.Locale.ROOT);
        name = clean.codePointCount(0, clean.length()) <= LONGEST_NAME ? clean : clean.substring(0, clean.offsetByCodePoints(0, LONGEST_NAME)).strip();
        setChanged();
    }

    /** Whether a turret stands here that is no wreck. */
    public boolean standing() {
        return !turret.isEmpty() && !health.wrecked();
    }

    /** The rounds in all its stacks. */
    public int roundsLeft() {
        int n = 0;
        for (int i = 0; i < rounds.getSlots(); i++) n += rounds.getStackInSlot(i).getCount();
        return n;
    }

    /** Takes rounds for a shot, from the last stack back. */
    void spendRounds(int n) {
        for (int i = rounds.getSlots() - 1; i >= 0 && n > 0; i--) n -= rounds.extractItem(i, n, false).getCount();
    }

    /** The turret standing here, or an empty stack. Never to be changed by the caller. */
    public ItemStack turret() {
        return turret;
    }

    public TurretMount mount() {
        return TurretBaseBlock.mount(getBlockState());
    }

    // ---- where the turret is

    /** The middle of the block its foot fills. */
    public Vec3 stand() {
        return Vec3.atCenterOf(worldPosition);
    }

    /** Whether the turret is where it can turn and fire. */
    public boolean raised() {
        return true;
    }

    /** Whether players near are told nothing of its turret, nor hear it: a hidden one that is shut. */
    public boolean hushed() {
        return false;
    }

    /** What a hit does to the turret as it stands, of what it would do to one in the open; one that is not raised has its shield folded away. */
    double open() {
        return 1;
    }

    /** Something has just hit it. */
    void struck() {
    }

    /** Whether a hit on it makes no sound: a hidden one that is shut and stays shut. */
    boolean mute() {
        return false;
    }

    /** What keeps the turret from coming up to fire, or null: only a hidden one has to. */
    @Nullable
    Component keptIn() {
        return null;
    }

    /** The space base and turret fill, for a blast to be measured to. */
    AABB body() {
        return new AABB(worldPosition).minmax(new AABB(worldPosition.relative(mount().facing())).deflate(0.125));
    }

    /** Where a blast takes it, and where the lowest of the three points is that a blast has to see. */
    Vec3 heart() {
        return body().getCenter();
    }

    Vec3 foot() {
        return stand();
    }

    /** Whether the block here is its own, or its turret's. */
    boolean own(BlockPos at) {
        return at.equals(worldPosition) || at.equals(worldPosition.relative(mount().facing()));
    }

    /** Whether it is mounted on the block here. */
    boolean restsOn(BlockPos at) {
        return at.equals(worldPosition.relative(mount().facing().getOpposite()));
    }

    /** Takes away what fills the turret's place in the world. */
    void clearBody() {
        BlockPos before = worldPosition.relative(mount().facing());
        if (level != null && level.getBlockState(before).is(ModBlocks.TURRET_BODY.get())) level.removeBlock(before, false);
    }

    // ---- whose it is

    @Nullable
    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void own(Player player) {
        owner = player.getUUID();
        ownerName = player.getGameProfile().getName();
        setChanged();
        sync();
    }

    /** Whether this player may open, load, turn and unload it (D751): the owner, their team, and an admin in creative. Asked on the server. */
    public boolean mayUse(Player player) {
        return ofSide(owner, player);
    }

    /** Whether {@code player} is of the side of whoever owns a base. */
    static boolean ofSide(@Nullable UUID owner, Player player) {
        return owner == null || player.isCreative() || owner.equals(player.getUUID())
                || player.getServer() != null && BspCore.sameTeam(player.getServer(), owner, player.getUUID());
    }

    /** Whether the turret standing here keeps this player from mining it (D752); a client cannot tell, so it is only ever the server that says so. */
    boolean guards(Player player) {
        return level != null && !level.isClientSide && standing() && !mayUse(player);
    }

    /** The same, and whether a fight does so to its own side: a turret just hit is not saved by taking it down (D787). */
    boolean holds(Player player) {
        return guards(player) || level != null && !level.isClientSide && standing() && !player.isCreative() && health.fight() > 0;
    }

    /** The same of the base itself, which its own side does not take from under a wreck either, nor empty, while a fight goes on: set down again it would take a fresh turret at once (D799). */
    boolean keeps(Player player) {
        return holds(player) || level != null && !level.isClientSide && !player.isCreative() && health.fight() > 0 && mayUse(player);
    }

    /** Tells a player who starts to mine a guarded base or turret why they get nowhere. */
    void warn(Player player) {
        if (guards(player)) player.displayClientMessage(TurretBaseBlock.says("shoot_it"), true);
        else if (keeps(player)) player.displayClientMessage(inFight(), true);
    }

    Component inFight() {
        return TurretBaseBlock.says("in_fight", (health.fight() + 19) / 20);
    }

    /** The last word on any breaking by a player, a weapon's too, which goes by this event and not by mining speed. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        BlockState state = event.getState();
        TurretBaseBlockEntity base = of(event.getLevel(), event.getPos());
        if (base != null && (state.is(ModBlocks.TURRET_BODY.get()) ? base.holds(event.getPlayer()) : base.keeps(event.getPlayer()))) event.setCanceled(true);
        if (state.is(ModBlocks.TURRET_AI.get()) && event.getLevel().getBlockEntity(event.getPos()) instanceof TurretAiBlockEntity ai && ai.guards(event.getPlayer())) event.setCanceled(true);
    }

    /** Whether this is a turret, the base one stands on or the AI block that runs one: no shot or blast breaks either as it would a block. */
    public static boolean stands(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state) {
        return TurretHits.at(level, pos) != null
                || state.is(ModBlocks.TURRET_AI.get()) && level.getBlockEntity(pos) instanceof TurretAiBlockEntity ai && ai.guarded();
    }

    // ---- the turret

    /** Sets the turret {@code player} holds on the base: the refusal, or null when it stands. */
    @Nullable
    public Component set(ItemStack held, Player player) {
        if (!(level instanceof ServerLevel server)) return TurretBaseBlock.says("has_turret");
        Component why = unfit(held, player);
        if (why != null) return why;
        Direction facing = getBlockState().getValue(TurretBaseBlock.FACING);
        BlockPos before = worldPosition.relative(facing);
        BlockState body = ModBlocks.TURRET_BODY.get().defaultBlockState().setValue(TurretBodyBlock.FACING, facing);
        if (level.isOutsideBuildHeight(before) || !level.getBlockState(before).canBeReplaced() || !level.isUnobstructed(body, before, CollisionContext.empty())) return TurretBaseBlock.says("no_room");
        if (!RegionGuard.blockPlaceAllowed(server, before, player)) return TurretBaseBlock.says("not_here");
        BlockSnapshot was = BlockSnapshot.create(level.dimension(), level, before);
        level.setBlock(before, body, 3);
        if (ForgeEventFactory.onBlockPlace(player, was, facing)) {
            was.restore(true, false);
            return TurretBaseBlock.says("not_here");
        }
        lay(held, player);
        return null;
    }

    /** The turret in the hand is this base's from here on. */
    void lay(ItemStack held, Player player) {
        turret = player.getAbilities().instabuild ? held.copyWithCount(1) : held.split(1);
        health.laid();
        look();
        if (level != null) TurretLink.joined(level);
    }

    /** Why this turret cannot be set on any base at this moment, or null. */
    @Nullable
    Component unfit(ItemStack held, Player player) {
        if (!turret.isEmpty()) return TurretBaseBlock.says("has_turret");
        if (BspCore.isKit(held)) return TurretBaseBlock.says("kit");
        TurretSpec spec = TurretItem.specOf(held);
        if (spec == null || !TurretValidation.isValid(spec)) return TurretBaseBlock.says("no_build");
        if (!takes(spec)) return TurretBaseBlock.says("too_big");
        // one shot down is not made good by a fresh one while the fight goes on; its wreck may stand here again
        return TurretItem.hurtOf(held) < 1 && !player.isCreative() && health.fight() > 0 ? inFight() : null;
    }

    /** Runs a key's operation: the refusal, or null when it ran. */
    @Nullable
    public Component run(int op, Player player) {
        if (level == null || level.isClientSide || !mayUse(player)) return TurretBaseBlock.says("not_yours", ownerName);
        if (op == OP_TURN) {
            TurretMount was = mount();
            quarter();
            gun.turned((ServerLevel) level, was);
            return null;
        }
        if (op != OP_LIFT || turret.isEmpty()) return TurretBaseBlock.says("no_turret");
        if (standing() && !player.isCreative() && health.fight() > 0) return inFight();
        ItemStack off = takeOff();
        clearBody();
        player.getInventory().placeItemBackInInventory(off);
        return null;
    }

    /** Turns the turret's front a quarter round. */
    void quarter() {
        if (level != null) level.setBlock(worldPosition, getBlockState().cycle(TurretBaseBlock.TURN), 3);
    }

    /** The turret's upper half was broken: the turret falls off, and the base keeps its rounds and charge. */
    void bodyBroken() {
        if (level == null || turret.isEmpty()) return;
        boolean wreck = health.wrecked();
        fall(level, drops(), takeOff(), wreck);
    }

    /** Where a turret knocked off this base falls: a hidden one's own space is walled in. */
    Vec3 drops() {
        return Vec3.atCenterOf(worldPosition);
    }

    /** What falls off a broken base: a wreck lies where only its own side can take it, and never vanishes (D778); anything else is an ordinary drop. */
    private void fall(Level level, Vec3 at, ItemStack off, boolean wreck) {
        if (off.isEmpty()) return;
        if (wreck && owner != null) TurretWreckEntity.lay(level, at, off, owner, ownerName);
        else Containers.dropItemStack(level, at.x - 0.5, at.y - 0.5, at.z - 0.5, off);
    }

    /** Its turret has just become a wreck: nobody holds its controls, and everyone sees it. */
    void wrecked() {
        gun.release(TurretBaseBlock.says("wrecked"));
        sync();
    }

    /** The base whose block, or whose turret's upper half, this is; else null. */
    @Nullable
    public static TurretBaseBlockEntity of(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(ModBlocks.TURRET_BASE.get()) && level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be ? be
                : state.getBlock() instanceof HiddenBaseBlock ? HiddenBaseBlock.of(level, pos)
                : state.getBlock() instanceof SiegeTurretBlock ? SiegeTurretBlock.of(level, pos)
                : state.is(ModBlocks.TURRET_BODY.get()) ? TurretBodyBlock.base(level, pos, state) : null;
    }

    // ---- the wrench

    /** What a Turret Wrench does here in this mode, and what to tell its holder. Asked on the server. */
    @Nullable
    public Component wrench(TurretWrenchItem.Mode mode, Player player) {
        if (!(level instanceof ServerLevel server) || !mayUse(player)) return TurretBaseBlock.says("not_yours", ownerName);
        Component why = switch (mode) {
            case TURN -> run(OP_TURN, player);
            case PICK_UP -> turret.isEmpty() ? pickUp(server, player) : run(OP_LIFT, player);
            case REPAIR -> repair(player);
        };
        if (why == null) tap(server, player);
        if (why != null || mode != TurretWrenchItem.Mode.REPAIR) return why;
        return TurretBaseBlock.says("repaired", (int) Math.ceil(health.left() * 100 - 1e-9));
    }

    /** The world's time at which the wrench that has just done its work lands on the turret, or 0. */
    private long tapAt;
    @Nullable
    private Player tapBy;

    /** The wrench is raised first (D791): it is heard, with a few sparks, as it lands. One that has no more ticks to wait in is heard at once. */
    void tap(ServerLevel server, Player by) {
        tapBy = by;
        if (isRemoved() || stopped()) land(server);
        else tapAt = server.getGameTime() + TurretWrenchItem.LANDS;
    }

    private void land(ServerLevel server) {
        Player by = tapBy;
        tapAt = 0;
        tapBy = null;
        if (hushed()) { // a tap or a spark on a shut hidden base would show others what it is
            if (by != null) ModSounds.tell(by, ModSounds.TURRET_WRENCH);
            return;
        }
        ModSounds.play(server, worldPosition, ModSounds.TURRET_WRENCH);
        if (isRemoved()) return;
        Vec3 at = stand().add(Vec3.atLowerCornerOf(mount().facing().getNormal()).scale(raised() ? 0.6 : -0.4));
        server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 7, 0.2, 0.2, 0.2, 0.25);
    }

    /** Whether it had power when last asked, for the sound of losing it and getting it back: null for no turret, or one just loaded or set. And when it last made that sound: a base that lives from hand to mouth does not click on and off. */
    @Nullable
    private Boolean alive;
    private long spoke = -POWER_QUIET;
    private static final int POWER_QUIET = 100;

    private void power() {
        if (!(level instanceof ServerLevel server)) return;
        Boolean now = standing() ? (Boolean) (!stopped() && energy.getEnergyStored() > 0) : null;
        if (now != null && alive != null && !now.equals(alive) && Math.abs(server.getGameTime() - spoke) >= POWER_QUIET && !hushed()) {
            spoke = server.getGameTime();
            ModSounds.play(server, worldPosition, now ? ModSounds.TURRET_POWER_UP : ModSounds.TURRET_POWER_DOWN);
        }
        alive = now;
    }

    /** The empty base into the holder's pack with its rounds; its charge is lost, as when it is mined. */
    @Nullable
    private Component pickUp(ServerLevel server, Player player) {
        if (keeps(player)) return inFight();
        if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(server, worldPosition, getBlockState(), player))) return TurretBaseBlock.says("not_here");
        java.util.List<ItemStack> all = new java.util.ArrayList<>();
        if (!player.isCreative()) all.add(new ItemStack(getBlockState().getBlock()));
        for (net.minecraftforge.items.ItemStackHandler store : stores()) for (int i = 0; i < store.getSlots(); i++) {
            all.add(store.getStackInSlot(i));
            store.setStackInSlot(i, ItemStack.EMPTY);
        }
        server.removeBlock(worldPosition, false);
        for (ItemStack s : all) if (!s.isEmpty()) player.getInventory().placeItemBackInInventory(s);
        return null;
    }

    /** One ingot of the chassis's metal mends a quarter, once nothing has hit the turret for a while (D776); a wreck works again from the first (D777). */
    @Nullable
    private Component repair(Player player) {
        if (turret.isEmpty()) return TurretBaseBlock.says("nothing_here");
        TurretSpec spec = TurretItem.specOf(turret);
        if (sheet() == null) return TurretBaseBlock.says("no_build");
        if (TurretItem.hurtOf(turret) <= 0) return TurretBaseBlock.says("whole");
        if (!player.isCreative()) {
            if (health.fight() > 0) return inFight();
            WeaponMaterial metal = WeaponData.material(spec.part(PartKind.CHASSIS).material());
            ItemStack ingot = ingot(player, metal);
            if (ingot.isEmpty()) return TurretBaseBlock.says("missing", ingotName(metal)).copy().withStyle(net.minecraft.ChatFormatting.RED);
            ingot.shrink(1);
        }
        health.mend();
        sync();
        return null;
    }

    private static net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag(WeaponMaterial metal) {
        return net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, metal.tag());
    }

    /** The first ingot of this metal the player carries, or an empty stack. A raid kit's is not theirs to spend. */
    public static ItemStack ingot(Player player, WeaponMaterial metal) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (!s.isEmpty() && s.is(tag(metal)) && !BspCore.isKit(s)) return s;
        }
        return ItemStack.EMPTY;
    }

    /** What to call an ingot of this metal: the first item the pack has for it. */
    public static Component ingotName(WeaponMaterial metal) {
        return net.minecraftforge.registries.ForgeRegistries.ITEMS.tags().getTag(tag(metal)).stream().findFirst().map(net.minecraft.world.item.Item::getDescription)
                .orElseGet(() -> Component.translatable("material." + com.mrgregles.bsp_weapons.BspWeapons.MODID + "." + metal.id().getPath()));
    }

    ItemStack takeOff() {
        ItemStack off = turret;
        turret = ItemStack.EMPTY;
        if (level instanceof ServerLevel server) TotemWatch.lost(server, worldPosition);
        gun.release(null);
        gun.rest();
        health.rest();
        look();
        if (level != null) TurretLink.joined(level);
        return off;
    }

    /** The base takes the look of what stands on it, and everyone is told. */
    void look() {
        setChanged();
        BlockState now = getBlockState(), then = now.setValue(TurretBaseBlock.LIGHT, TurretLook.mantis(TurretItem.specOf(turret)));
        if (now != then && level != null) level.setBlock(worldPosition, then, 3);
        sync();
    }

    /** The figures of the turret standing here, or null when there is none. */
    @Nullable
    public TurretSheet sheet() {
        TurretSpec spec = TurretItem.specOf(turret);
        return spec == null || !TurretValidation.isValid(spec) ? null : TurretCalculator.compute(spec);
    }

    /** How many seconds a turret of these figures can keep firing on this charge and these rounds: none at all without charge, whatever it fires. */
    public static int lasts(TurretSheet s, int charge, int rounds) {
        double rate = s.get(Stat.FIRE_RATE), volleys = Double.MAX_VALUE;
        if (s.energy() > 0) volleys = charge / s.energy();
        if (s.rounds() > 0) volleys = Math.min(volleys, rounds / s.rounds());
        return rate <= 0 || charge <= 0 ? 0 : (int) Math.min(359999, volleys / rate);
    }

    /** One look a second, each base in its own tick: a standing turret draws its idle charge (D710). An empty base draws none. */
    public void serverTick() {
        if (level instanceof ServerLevel server) {
            if (joins()) mind.tick(server);
            health.tick(server);
            if (!gun.idle()) gun.tick(server);
            if (tapAt != 0 && server.getGameTime() >= tapAt) land(server);
            power();
        }
        if (level == null || !standing() || Math.floorMod(level.getGameTime() + worldPosition.hashCode(), EVERY) != 0) return;
        if (energy.getEnergyStored() > 0) energy.spend(WeaponsConfig.TURRET_IDLE_CHARGE.get() * EVERY);
    }

    // ---- telling, saving

    /** Whether an EMP holds it, as the server knows it or a client last heard it. */
    public boolean stopped() {
        if (level == null) return false;
        return level.isClientSide ? level.getGameTime() < stoppedUntil : EmpStops.stopped(level, worldPosition);
    }

    /** Told by {@link EmpStops} that an EMP has just stopped it. */
    public void onStopped() {
        gun.release(TurretBaseBlock.says("emp_holds")); // at once: a stopped machine has no ticks to find out in
        health.drop();
        if (level instanceof ServerLevel server) gun.doing(server, false, false);
        power();
        sync();
    }

    /** Saved at once; clients hear of it at every twentieth of the store, and as it runs out or gets its first charge. */
    private void energyChanged() {
        setChanged();
        if (energy.getEnergyStored() == 0) health.drop();
        int e = energy.getEnergyStored(), step = e == 0 ? 0 : 1 + (int) (20L * e / Math.max(1, energy.getMaxEnergyStored()));
        if (step == lastStep) return;
        lastStep = step;
        if (!hushed()) sync(); // a shut hidden base tells nobody of its charge, and a cable that tops it up would have it told each second
    }

    void sync() {
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) return energyCap.cast();
        if (cap == ForgeCapabilities.ITEM_HANDLER) return itemCap.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
        itemCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energy);
        itemCap = LazyOptional.of(() -> piped);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Rounds", rounds.serializeNBT());
        if (hub != null) tag.put("Hub", NbtUtils.writeBlockPos(hub));
        if (!name.isEmpty()) tag.putString("Name", name);
        shared(tag);
    }

    void shared(CompoundTag tag) {
        tag.putInt("Energy", energy.getEnergyStored());
        if (!turret.isEmpty()) tag.put("Turret", turret.save(new CompoundTag()));
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.put("Gun", gun.save());
        tag.put("Health", health.save());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Rounds")) rounds.deserializeNBT(tag.getCompound("Rounds"));
        hub = tag.contains("Hub") ? NbtUtils.readBlockPos(tag.getCompound("Hub")) : null;
        name = tag.getString("Name");
        energy.set(tag.getInt("Energy"));
        turret = tag.contains("Turret") ? ItemStack.of(tag.getCompound("Turret")) : ItemStack.EMPTY;
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        gun.load(tag.getCompound("Gun"));
        health.load(tag.getCompound("Health"));
        if (tag.contains("Doing")) gun.heard(tag.getByte("Doing") == 1, tag.getByte("Doing") == 2);
        stoppedUntil = (level == null ? 0 : level.getGameTime()) + tag.getInt("Stopped");
    }

    /** What clients get: all but the rounds, which the menu carries. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        shared(tag);
        if (level != null) tag.putInt("Stopped", EmpStops.left(level, worldPosition));
        tag.putByte("Doing", (byte) (gun.watching() ? 1 : gun.hunting() ? 2 : 0));
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The base, the turret and as far as its barrels swing: out of view, nothing of it is drawn. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1);
    }

    /** Broken, replaced or unloaded: nobody holds its controls. */
    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) gun.release(null);
        if (level instanceof ServerLevel server) mind.gone(server);
        super.setRemoved();
    }

    /** Drops the turret and the rounds; the charge is lost, as with every machine. */
    void dropContents(Level level, BlockPos pos) {
        fall(level, Vec3.atCenterOf(pos), turret, health.wrecked());
        if (level instanceof ServerLevel server) TotemWatch.lost(server, pos);
        turret = ItemStack.EMPTY;
        for (net.minecraftforge.items.ItemStackHandler store : stores()) for (int i = 0; i < store.getSlots(); i++) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), store.getStackInSlot(i));
    }

    /** What it keeps besides its turret, which goes where the base goes. */
    java.util.List<net.minecraftforge.items.ItemStackHandler> stores() {
        return java.util.List.of(rounds);
    }

    /** Empties it without dropping anything, for what replaces the block having copied it (D504). */
    @Override
    public void clearContent() {
        turret = ItemStack.EMPTY;
        for (net.minecraftforge.items.ItemStackHandler store : stores()) for (int i = 0; i < store.getSlots(); i++) store.setStackInSlot(i, ItemStack.EMPTY);
        setChanged();
        sync();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_base.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new TurretBaseMenu(windowId, inventory, this);
    }
}
