package com.mrgregles.bsp_weapons.alarm;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock.Light;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.Disguise;
import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.Disguising;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubReach;
import com.mrgregles.bsp_weapons.turret.TurretLink;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.items.ItemStackHandler;

/**
 * What either alarm holds (D883 to D898): its owner, its charge, a Wireless Upgrade, what it is joined to, and how long ago it last
 * had a sign of trouble. It has no turret to itself: several alarms may go off for one.
 */
public class AlarmBlockEntity extends BlockEntity implements Disguised, Disguising.Sided, Clearable {
    /** Ticks between two looks at its turrets, for which it also pays, and between two searches for them, unasked and at the soonest. */
    static final int EVERY = 5, SEARCH = 200, SOONEST = 20;
    /** Ticks after its own signal that redstone at its back may still be that signal's. */
    static final int ECHO = 40;
    /** How much more than its next draw it must hold to come back on, so that a trickle of charge does not have it stutter. */
    private static final int STARTS = 20;

    @Nullable
    private UUID owner;
    private String ownerName = "";
    private final Disguise disguise = new Disguise(this);
    private final ItemStackHandler upgrade = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            changes = -1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ModItems.WIRELESS_UPGRADE.get()) && !BspCore.isKit(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }
    };
    private final MachineEnergy energy = new MachineEnergy(WeaponsConfig.ALARM_CAPACITY.get(), WeaponsConfig.ALARM_MAX_RECEIVE.get());
    private final LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energy);
    /** The bases its cable comes to, and the Hubs its cable or its wireless does. */
    private List<BlockPos> bases = List.of();
    private Set<BlockPos> hubs = Set.of();
    private int changes = -1;
    private long looked = Long.MIN_VALUE;
    /** Whether it could pay its last draw. */
    private boolean on;
    /** The ticks it is still set off, and still silenced. Counted down, so that no clock that jumps leaves it howling. */
    private int trouble, silence;
    /** Whether redstone is at its back, and whether that began while it gave its own signal, and so may be that. */
    private boolean fed, own;
    private long gave = Long.MIN_VALUE;
    /** What set it off last, and the turret that did, for its screen. */
    private AlarmView.Cause cause = AlarmView.Cause.NONE;
    private String by = "";
    @Nullable
    private BlockPos causedBy;
    /** Which siren it sounds, by its number. */
    private int siren;

    /** What a client's ears are told of each tick in which it moves or sounds. */
    @FunctionalInterface
    public interface Steps {
        void at(AlarmBlockEntity alarm, double from, double to);
    }

    public static Steps STEPS = (alarm, from, to) -> { };
    /** On a client: how far out it is, less than none before its first tick, and how its lamp turns. */
    /** How high the lamp burns over the block's middle, in blocks: before a Fold-out Alarm's surface, and under the Beacon's glass. */
    private static final double LAMP_OUT = (8 + AlarmMotion.LOW + AlarmMotion.CLIMB + 5.9) / 16, LAMP_UNDER_GLASS = (9.2 - 8) / 16;
    private final AlarmBeams beams = new AlarmBeams();
    private double out = -1, outWas = -1, angle = 0.6, angleWas = 0.6, speed;

    public AlarmBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ALARM_ENTITY.get(), pos, state);
        energy.onChange(this::setChanged);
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
        changes = -1;
        setChanged();
    }

    /** The owner, their team, and an admin in creative, as with a turret's base. Asked on the server. */
    @Override
    public boolean mayUse(Player player) {
        return owner == null || player.isCreative() || owner.equals(player.getUUID())
                || player.getServer() != null && BspCore.sameTeam(player.getServer(), owner, player.getUUID());
    }

    private boolean sides(ServerLevel server, @Nullable UUID other) {
        return Objects.equals(owner, other) || owner != null && other != null && BspCore.sameTeam(server.getServer(), other, owner);
    }

    // ---- its upgrade, its charge

    public boolean wireless() {
        return !upgrade.getStackInSlot(0).isEmpty();
    }

    Component fit(ItemStack held) {
        Component name = held.getHoverName();
        if (wireless()) return AlarmBlock.says("no_room", name);
        if (!upgrade.isItemValid(0, held)) return AlarmBlock.says("not_here", name);
        upgrade.setStackInSlot(0, held.split(1));
        return AlarmBlock.says("fitted", name);
    }

    Component takeOut(Player player) {
        ItemStack out = upgrade.extractItem(0, 1, false);
        Component name = out.getHoverName();
        ItemHandlerHelper.giveItemToPlayer(player, out);
        return AlarmBlock.says("took", name);
    }

    public MachineEnergy energy() {
        return energy;
    }

    public boolean stopped() {
        return EmpStops.stopped(level, worldPosition);
    }

    public boolean works() {
        return on && !stopped();
    }

    // ---- what it is joined to

    /** The turrets it goes off for at present: those its cable comes to, the nearest eight, and all that a Hub it is joined to commands. */
    public List<TurretBaseBlockEntity> turrets() {
        if (!(level instanceof ServerLevel server)) return List.of();
        Set<TurretBaseBlockEntity> out = new LinkedHashSet<>();
        for (BlockPos at : bases) if (server.isLoaded(at) && server.getBlockEntity(at) instanceof TurretBaseBlockEntity base && sides(server, base.owner()) && !base.turret().isEmpty()) out.add(base);
        for (BlockPos at : hubs) {
            if (!server.isLoaded(at) || !(server.getBlockEntity(at) instanceof TurretHubBlockEntity hub) || !sides(server, hub.owner())) continue;
            if (!cabled.contains(at) && !hears(hub)) continue;
            for (TurretHubBlockEntity.Assigned t : hub.turrets()) {
                TurretBaseBlockEntity base = hub.controls(t.base());
                if (base != null) out.add(base);
            }
        }
        return List.copyOf(out);
    }

    /** Those of its Hubs that its cable comes to. */
    private Set<BlockPos> cabled = Set.of();

    /** Whether it is joined to this Hub without cable: both hold a Wireless Upgrade, and it is within the Hub's reach. */
    private boolean hears(TurretHubBlockEntity hub) {
        double reach = hub.wirelessReach();
        return wireless() && reach > 0 && hub.getBlockPos().distSqr(worldPosition) <= reach * reach;
    }

    private void look(ServerLevel server) {
        changes = TurretLink.joins(server);
        looked = server.getGameTime();
        TurretHubReach.Met met = TurretHubReach.from(server, worldPosition, getBlockState().getValue(AlarmBlock.FACING), WeaponsConfig.ALARM_CABLE_REACH.get());
        List<BlockPos> near = new ArrayList<>();
        for (BlockPos at : met.bases()) {
            if (near.size() >= WeaponsConfig.ALARM_TURRETS.get()) break;
            if (server.getBlockEntity(at) instanceof TurretBaseBlockEntity base && !base.turret().isEmpty() && sides(server, base.owner())) near.add(at);
        }
        bases = List.copyOf(near);
        cabled = Set.copyOf(met.hubs());
        Set<BlockPos> all = new LinkedHashSet<>(met.hubs());
        if (wireless()) all.addAll(TurretHubReach.hubs(server));
        hubs = all;
    }

    /** What of a turret sets it off: it has found someone, was hit since the last look, or is a hidden one that opens for someone it senses. */
    private static AlarmView.Cause why(TurretBaseBlockEntity base) {
        return base.mind().target() != null ? AlarmView.Cause.SEES : base.health().calm() <= EVERY ? AlarmView.Cause.HIT : base.roused() ? AlarmView.Cause.OPENS : AlarmView.Cause.NONE;
    }

    private boolean troubled() {
        for (TurretBaseBlockEntity base : turrets()) {
            AlarmView.Cause now = why(base);
            if (now == AlarmView.Cause.NONE) continue;
            blame(now, base);
            return true;
        }
        return false;
    }

    // ---- redstone at its back

    /**
     * Redstone at its back is a sign of trouble for as long as it is there. What begins while the alarm gives its own signal, or
     * before that has died away, may be that signal led round, and does not count until it has gone or outlasted it.
     */
    void feel() {
        if (level == null || level.isClientSide || isRemoved() || !(getBlockState().getBlock() instanceof AlarmBlock)) return;
        Direction back = getBlockState().getValue(AlarmBlock.FACING).getOpposite();
        long now = level.getGameTime();
        boolean gives = getBlockState().getValue(AlarmBlock.LIGHT) == Light.SOUND, echo = gives || gave != Long.MIN_VALUE && gave <= now && now - gave < ECHO;
        boolean was = fed;
        fed = level.hasSignal(worldPosition.relative(back), back);
        own = fed && echo && (own || !was);
        if (!fed || own) return;
        if (!was || trouble <= 0) blame(AlarmView.Cause.REDSTONE, null);
        trouble = stays();
        if (!was) show();
    }

    // ---- its tick

    private static int stays() {
        return WeaponsConfig.ALARM_STAYS.get() * 20;
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel server)) return;
        if (trouble > 0) trouble--;
        if (silence > 0) silence--;
        long now = server.getGameTime();
        if (Math.floorMod(now + worldPosition.hashCode(), EVERY) != 0 || stopped()) return;
        long since = now - looked;
        if (looked == Long.MIN_VALUE || since < 0 || since >= SEARCH || since >= SOONEST && changes != TurretLink.joins(server)) look(server);
        if (troubled()) trouble = stays();
        feel();
        int cost = (trouble > 0 && silence == 0 ? WeaponsConfig.ALARM_SOUND_CHARGE.get() : WeaponsConfig.ALARM_CHARGE.get()) * EVERY;
        on = energy.getEnergyStored() >= (on ? cost : Math.min((long) cost * STARTS, energy.getMaxEnergyStored()));
        if (on && cost > 0) energy.spend(cost);
        show();
    }

    // ---- its screen

    /** The orders its screen gives, and the first of four that choose its siren. */
    public static final int SILENCE = 0, HEAR = 1, TEST = 2, BARE = 3, UPGRADE = 4, SIREN = 8;
    /** How long a test lasts, in ticks: long enough to hear it and to see what its signal switches. */
    private static final int TRIED = 60;

    /** Carries out an order of its owner's side, which whoever calls has seen to: what there is to say of it, or null. One that does not fit how the alarm stands does nothing. */
    @Nullable
    public Component run(int order, Player player) {
        if (player.containerMenu instanceof AlarmMenu menu) menu.ordered();
        switch (order) {
            case SILENCE -> {
                if (!works() || trouble <= 0 || silence > 0) return null;
                silence = WeaponsConfig.ALARM_SILENCE.get() * 20;
                show();
                return AlarmBlock.says("silenced", WeaponsConfig.ALARM_SILENCE.get());
            }
            case HEAR -> {
                if (silence <= 0) return null;
                silence = 0;
                show();
                return AlarmBlock.says("heard");
            }
            case TEST -> {
                if (!works() || trouble > 0 || silence > 0) return null;
                trouble = TRIED;
                blame(AlarmView.Cause.TEST, null);
                show();
            }
            case BARE -> disguise.bare();
            case UPGRADE -> {
                if (wireless()) return takeOut(player);
                for (ItemStack held : player.getInventory().items) if (upgrade.isItemValid(0, held)) return fit(held);
                return AlarmBlock.says("none_held", ModItems.WIRELESS_UPGRADE.get().getDescription());
            }
            default -> {
                if (order >= SIREN && order < SIREN + Siren.values().length) siren(Siren.of(order - SIREN));
            }
        }
        return null;
    }

    public void open(ServerPlayer player) {
        NetworkHooks.openScreen(player, new SimpleMenuProvider((window, inventory, who) -> new AlarmMenu(window, this, player), getBlockState().getBlock().getName()), buf -> {
            buf.writeBlockPos(worldPosition);
            view().write(buf);
        });
    }

    /** What its screen shows; those that set it off come first where there are more than it has room for. */
    public AlarmView view() {
        List<AlarmView.Row> rows = new ArrayList<>();
        List<TurretBaseBlockEntity> all = turrets();
        boolean off = trouble > 0;
        int more = Math.max(0, all.size() - AlarmView.ROWS);
        if (more > 0) {
            all = new ArrayList<>(all);
            all.sort(java.util.Comparator.comparing(b -> !(off && hot(b))));
        }
        for (TurretBaseBlockEntity base : all.subList(0, Math.min(AlarmView.ROWS, all.size()))) rows.add(new AlarmView.Row(base.turret().copy(), base.name(), off && hot(base)));
        return new AlarmView(rows, more, off ? cause : AlarmView.Cause.NONE, off ? by : "", off && fed && !own, works(), stopped(),
                getBlockState().getBlock() instanceof FoldOutAlarmBlock && level instanceof ServerLevel server && covered(server), wireless(), energy.getEnergyStored(), energy.getMaxEnergyStored(), (silence + 19) / 20);
    }

    private boolean hot(TurretBaseBlockEntity base) {
        return base.getBlockPos().equals(causedBy) || why(base) != AlarmView.Cause.NONE;
    }

    private void blame(AlarmView.Cause what, @Nullable TurretBaseBlockEntity who) {
        cause = what;
        by = who == null ? "" : who.name();
        causedBy = who == null ? null : who.getBlockPos();
    }

    /** Whether something before it keeps it from folding out. */
    private boolean covered(ServerLevel server) {
        BlockPos front = worldPosition.relative(getBlockState().getValue(AlarmBlock.FACING));
        return !server.isLoaded(front) || !server.getBlockState(front).canBeReplaced();
    }

    /** Its light, its signal and whether it is out take after what it does. Without power it stays as far out as it was. */
    private void show() {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        BlockState was = getBlockState();
        if (!(was.getBlock() instanceof AlarmBlock block)) return;
        Light light = !works() ? Light.OFF : trouble <= 0 ? Light.WATCH : silence > 0 ? Light.SILENT : Light.SOUND;
        BlockState then = was.setValue(AlarmBlock.LIGHT, light);
        if (block.folds() && light != Light.OFF) then = then.setValue(FoldOutAlarmBlock.OUT, light.tripped() && !covered(server));
        if (then == was) return;
        setChanged();
        boolean gives = light == Light.SOUND, gaveIt = was.getValue(AlarmBlock.LIGHT) == Light.SOUND;
        if (gaveIt && !gives) gave = server.getGameTime();
        server.setBlock(worldPosition, then, gives != gaveIt ? 3 : 2);
    }

    /** Told by {@link EmpStops} that an EMP has just stopped it. */
    public void onStopped() {
        show();
    }

    // ---- its disguise

    @Override
    public Disguise disguise() {
        return disguise;
    }

    /** Out of its place, its front is not part of the wall. */
    @Nullable
    @Override
    public Direction gap() {
        BlockState state = getBlockState();
        return state.getBlock() instanceof FoldOutAlarmBlock && (state.getValue(FoldOutAlarmBlock.OUT) || out > 0) ? state.getValue(AlarmBlock.FACING) : null;
    }

    // ---- its siren, and how it moves on a client

    public Siren siren() {
        return Siren.of(siren);
    }

    /** Which of the sirens it sounds, told to everyone near. */
    public void siren(Siren to) {
        if (siren() == to) return;
        siren = to.ordinal();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    /** On a client, each tick: as its state says, a step further out or in, and its lamp a step round. Without power or under an EMP it stops as it is. */
    public void clientTick() {
        BlockState state = getBlockState();
        AlarmBlock.Light light = state.getValue(AlarmBlock.LIGHT);
        boolean folds = state.getBlock() instanceof FoldOutAlarmBlock, open = !folds || state.getValue(FoldOutAlarmBlock.OUT);
        if (out < 0) out = open ? 1 : 0; // come upon as it stands
        outWas = out;
        if (light != AlarmBlock.Light.OFF) out = AlarmMotion.step(out, open);
        angleWas = angle;
        speed = light == AlarmBlock.Light.OFF ? 0 : AlarmMotion.speed(speed, light, out);
        angle += speed / 20;
        if (angle > 2 * Math.PI) {
            angle -= 2 * Math.PI;
            angleWas -= 2 * Math.PI;
        }
        if (!light.tripped()) beams.forget();
        else if (level != null && level.hasNearbyAlivePlayer(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), 72))
            beams.look(level, worldPosition, AlarmBlock.turned(state.getValue(AlarmBlock.FACING)), folds ? LAMP_OUT : LAMP_UNDER_GLASS);
        if (outWas > 0 && out <= 0) disguise.redraw(); // its front is the wall's again
        if (folds && outWas != out || light == AlarmBlock.Light.SOUND) STEPS.at(this, outWas, out);
    }

    /** How far out it is at this moment on a client, 0 to 1. */
    public double out(float partial) {
        return out < 0 ? getBlockState().getValue(FoldOutAlarmBlock.OUT) ? 1 : 0 : outWas + (out - outWas) * partial;
    }

    /** How far its light gets before a block stops it. */
    public AlarmBeams beams() {
        return beams;
    }

    public double angle(float partial) {
        return angleWas + (angle - angleWas) * partial;
    }

    /** With its beams, which go round. */
    @Override
    public AABB getRenderBoundingBox() {
        BlockState state = getBlockState();
        return state.getBlock() instanceof AlarmBlock ? beams.with(worldPosition, state.getValue(AlarmBlock.FACING), state.getBlock() instanceof FoldOutAlarmBlock) : new AABB(worldPosition);
    }

    @Override
    public ModelData getModelData() {
        return getBlockState().getBlock() instanceof FoldOutAlarmBlock ? disguise.model() : ModelData.EMPTY;
    }

    /** On a client the block's own mesh goes by whether it is out. */
    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        if (level != null && level.isClientSide) requestModelDataUpdate();
    }

    /** A client is told its look, and nothing of whose it is or what it is joined to. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        disguise.save(tag);
        if (siren != 0) tag.putInt("Siren", siren);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        siren = tag.getInt("Siren");
        disguise.load(tag);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket packet) {
        handleUpdateTag(packet.getTag() == null ? new CompoundTag() : packet.getTag());
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- going, saving

    void dropContents(Level level, BlockPos pos) {
        if (wireless()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), upgrade.extractItem(0, 1, false));
    }

    /** Empties it without dropping anything, for what replaces the block having copied it. */
    @Override
    public void clearContent() {
        upgrade.setStackInSlot(0, ItemStack.EMPTY);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.put("Upgrade", upgrade.serializeNBT());
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putBoolean("On", on);
        tag.putInt("Trouble", trouble);
        if (trouble > 0 && cause != AlarmView.Cause.NONE) { // its screen still says why after a restart
            tag.putInt("Cause", cause.ordinal());
            tag.putString("By", by);
            if (causedBy != null) tag.putLong("CausedBy", causedBy.asLong());
        }
        tag.putInt("Silence", silence);
        tag.putInt("Siren", siren);
        tag.putBoolean("Fed", fed);
        tag.putBoolean("OwnSignal", own);
        disguise.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        if (tag.contains("Upgrade")) upgrade.deserializeNBT(tag.getCompound("Upgrade"));
        energy.set(tag.getInt("Energy"));
        on = tag.getBoolean("On");
        trouble = Math.max(0, Math.min(stays(), tag.getInt("Trouble")));
        int why = tag.getInt("Cause");
        cause = trouble > 0 && why > 0 && why < AlarmView.Cause.values().length ? AlarmView.Cause.values()[why] : AlarmView.Cause.NONE;
        by = cause == AlarmView.Cause.NONE ? "" : tag.getString("By");
        causedBy = cause != AlarmView.Cause.NONE && tag.contains("CausedBy") ? BlockPos.of(tag.getLong("CausedBy")) : null;
        silence = Math.max(0, Math.min(WeaponsConfig.ALARM_SILENCE.get() * 20, tag.getInt("Silence")));
        siren = tag.getInt("Siren");
        fed = tag.getBoolean("Fed");
        own = tag.getBoolean("OwnSignal");
        disguise.load(tag);
        changes = -1;
        looked = Long.MIN_VALUE;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        return cap == ForgeCapabilities.ENERGY && !isRemoved() ? energyCap.cast() : super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }
}
