package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A Siege turret's main space (D906): a base of its own that came with its turret and goes with it. Set down it unfolds, which takes
 * its time and in which it can be hurt but has no shield; asked for with a Turret Wrench it folds up, and is handed to whoever asked
 * if they are still there and nobody has hit it. It stores Siege Shells and far more charge than a small turret's base.
 */
public class SiegeTurretBlockEntity extends TurretBaseBlockEntity {
    /** How near whoever has it folded must be when it is done, in blocks. */
    private static final double NEAR = 8;
    /** How far it has unfolded, 0 to 1, a tick ago and by now; and which way it goes: 1 out, -1 folding up, 0 neither. */
    private double out, outBefore;
    private int going;
    /** What its screen asks for besides {@link #OP_LIFT}: its controls, and that it stops folding up. */
    public static final int OP_TAKE = 2, OP_UNFOLD = 3;
    /** On a client: told each step it takes as it unfolds or folds up, from where and to where. */
    public interface Steps {
        void moved(SiegeTurretBlockEntity base, double from, double to);
    }

    public static Steps STEPS = (base, from, to) -> {
    };
    /** A step longer than this is not one it took: this client has only just been told of it. */
    private static final double LEAP = 0.1;
    /** On a client: how far it had unfolded when last looked at, a leap away before that. */
    private double stood = -1;
    /** Who has it fold up. */
    @Nullable
    private UUID folds;

    public SiegeTurretBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SIEGE_TURRET_ENTITY.get(), pos, state, WeaponsConfig.SIEGE_CAPACITY.get(), WeaponsConfig.SIEGE_MAX_RECEIVE.get());
    }

    // ---- what it takes

    @Override
    boolean loads(ItemStack stack) {
        return stack.is(ModItems.SIEGE_SHELL.get());
    }

    @Override
    boolean takes(TurretSpec spec) {
        return TurretLook.siege(spec);
    }

    /** Puts what fits of the shells in hand into the rack, and says how many it holds. */
    Component load(ItemStack held, Player player) {
        ItemStack left = held.copy();
        for (int i = 0; i < rounds().getSlots() && !left.isEmpty(); i++) left = rounds().insertItem(i, left, false);
        if (!player.getAbilities().instabuild) held.setCount(left.getCount());
        return SiegeTurretBlock.says("shells", roundsLeft());
    }

    /** Nobody holds its controls before it stands, nor while it folds up. */
    @Nullable
    @Override
    Component keptIn() {
        return raised() && going == 0 ? null : tells();
    }

    /** How it stands, in a line. */
    Component tells() {
        if (health().wrecked()) return TurretBaseBlock.says("wrecked");
        if (stopped()) return TurretBaseBlock.says("emp_holds");
        if (going > 0) return SiegeTurretBlock.says("unfolding", (int) Math.ceil((1 - out) * WeaponsConfig.SIEGE_UNFOLD_TICKS.get() / 20));
        if (going < 0) return SiegeTurretBlock.says("folding");
        return SiegeTurretBlock.says("stands", (int) Math.ceil(health().left() * 100 - 1e-9), roundsLeft(), energy().getEnergyStored());
    }

    // ---- unfolding and folding

    /** It has just been set down by {@code player}, out of their hand. */
    void placed(ItemStack held, Player player) {
        own(player);
        lay(held, player);
        out = outBefore = 0;
        go(health().wrecked() ? 0 : 1); // a wreck lies folded until it is mended
    }

    private void go(int way) {
        going = way;
        if (way >= 0) folds = null;
        setChanged();
        sync();
    }

    /** How far it has unfolded, 0 to 1. */
    public double out(float partial) {
        return Mth.lerp(partial, outBefore, out);
    }

    @Override
    public boolean raised() {
        return out >= 1;
    }

    @Override
    boolean shields() {
        return raised();
    }

    /** A hit ends its folding up: it stands and fights. */
    @Override
    void struck() {
        if (going < 0) go(1);
    }

    @Override
    void wrecked() {
        going = 0; // it stays as it fell
        folds = null;
        super.wrecked();
    }

    private void step() {
        outBefore = out;
        if (going == 0) return;
        out = Mth.clamp(out + (going > 0 ? 1.0 / WeaponsConfig.SIEGE_UNFOLD_TICKS.get() : -1.0 / WeaponsConfig.SIEGE_FOLD_TICKS.get()), 0, 1);
    }

    @Override
    public void serverTick() {
        step();
        if (going > 0 && out >= 1) go(0);
        else if (going < 0 && out <= 0) {
            folded();
            if (isRemoved()) return;
        } else if (going == 0 && out < 1 && standing()) go(1); // mended, or loaded half way through
        if (going != 0) setChanged();
        super.serverTick();
    }

    public void clientTick() {
        step();
        if (going > 0 && out >= 1 || going < 0 && out <= 0) going = 0; // the server says what comes next
        if (stood != out && Math.abs(out - stood) <= LEAP) STEPS.moved(this, stood, out);
        stood = out;
    }

    /** All folded: it goes to whoever asked for it, or out again when they are not here for it. */
    private void folded() {
        if (!(level instanceof ServerLevel server)) return;
        ServerPlayer player = folds == null ? null : server.getServer().getPlayerList().getPlayer(folds);
        Component why = player == null || !player.isAlive() || player.isSpectator() || player.level() != level || body().distanceToSqr(player.position()) > NEAR * NEAR ? SiegeTurretBlock.says("left") : hand(server, player);
        if (why == null) return;
        if (player != null) player.displayClientMessage(why, true);
        go(1);
    }

    /** The turret and its shells into the player's pack; its charge is lost, as when any base is taken down. */
    @Nullable
    private Component hand(ServerLevel server, Player player) {
        if (!mayUse(player)) return TurretBaseBlock.says("not_yours", ownerName());
        if (keeps(player)) return inFight();
        if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(server, worldPosition, getBlockState(), player))) return TurretBaseBlock.says("not_here");
        List<ItemStack> all = new ArrayList<>();
        all.add(takeOff());
        for (ItemStackHandler store : stores()) for (int i = 0; i < store.getSlots(); i++) {
            all.add(store.getStackInSlot(i));
            store.setStackInSlot(i, ItemStack.EMPTY);
        }
        server.removeBlock(worldPosition, false);
        for (ItemStack s : all) if (!s.isEmpty()) player.getInventory().placeItemBackInInventory(s);
        return null;
    }

    /** The Turret Wrench's Pick Up has it fold up first; a wreck has nothing left to fold, and is taken as it lies. Asked again, it goes on folding for whoever asked last. */
    @Nullable
    @Override
    public Component wrench(TurretWrenchItem.Mode mode, Player player) {
        if (mode != TurretWrenchItem.Mode.PICK_UP) return super.wrench(mode, player);
        if (!(level instanceof ServerLevel server) || !mayUse(player)) return TurretBaseBlock.says("not_yours", ownerName());
        if (keeps(player)) return inFight();
        if (stopped()) return TurretBaseBlock.says("emp_holds");
        if (health().wrecked()) return hand(server, player);
        folds = player.getUUID();
        health().drop();
        if (going >= 0) {
            going = -1;
            setChanged();
            sync();
        }
        tap(server, player);
        return SiegeTurretBlock.says("folding");
    }

    @Nullable
    @Override
    public Component run(int op, Player player) {
        if (op == OP_LIFT) return wrench(TurretWrenchItem.Mode.PICK_UP, player); // it has no base to be lifted off
        if (op != OP_TAKE && op != OP_UNFOLD) return super.run(op, player);
        if (level == null || level.isClientSide || !mayUse(player)) return TurretBaseBlock.says("not_yours", ownerName());
        if (op == OP_UNFOLD) {
            if (going < 0) go(1);
            return null;
        }
        if (!(player instanceof ServerPlayer gunner)) return null;
        Component why = gun().take(gunner);
        if (why == null) gunner.closeContainer();
        return why;
    }

    /** Whether it is folding up. */
    public boolean folding() {
        return going < 0;
    }

    /** Whether it is unfolding. */
    public boolean unfolding() {
        return going > 0;
    }

    /** Whether this player stands near enough to use its screen. */
    boolean near(Player player) {
        return body().distanceToSqr(player.position()) <= NEAR * NEAR;
    }

    @Nullable
    @Override
    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int windowId, net.minecraft.world.entity.player.Inventory inventory, Player player) {
        return new SiegeTurretMenu(windowId, inventory, this);
    }

    // ---- where it is

    @Override
    public TurretMount mount() {
        return new TurretMount(Direction.UP, getBlockState().getValue(SiegeTurretBlock.FACING));
    }

    @Override
    void quarter() {
        if (level != null) level.setBlock(worldPosition, getBlockState().setValue(SiegeTurretBlock.FACING, getBlockState().getValue(SiegeTurretBlock.FACING).getClockWise()), 3);
    }

    /** Its foot has the look it was set down with. */
    @Override
    void look() {
        setChanged();
        sync();
    }

    @Override
    AABB body() {
        return new AABB(worldPosition.offset(-1, 0, -1), worldPosition.offset(2, 2, 2));
    }

    @Override
    Vec3 heart() {
        return stand().add(0, 0.5, 0);
    }

    @Override
    boolean own(BlockPos at) {
        return Math.abs(at.getX() - worldPosition.getX()) <= 1 && Math.abs(at.getZ() - worldPosition.getZ()) <= 1 && (at.getY() == worldPosition.getY() || at.getY() == worldPosition.getY() + 1);
    }

    /** Its other spaces go with its main one. */
    @Override
    void clearBody() {
    }

    /** As far as its barrels swing. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(3, 2, 3);
    }

    /** An AI block runs it from under any of its nine lower blocks. */
    @Override
    boolean restsOn(BlockPos at) {
        return at.getY() == worldPosition.getY() - 1 && Math.abs(at.getX() - worldPosition.getX()) <= 1 && Math.abs(at.getZ() - worldPosition.getZ()) <= 1;
    }

    // ---- saving

    @Override
    void shared(CompoundTag tag) {
        super.shared(tag);
        tag.putDouble("Out", out);
        tag.putByte("Going", (byte) going);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        double o = tag.getDouble("Out");
        boolean same = level != null && level.isClientSide && Math.abs(o - out) < 0.05; // this client is as far already: no jump
        if (!same) out = outBefore = Double.isFinite(o) ? Mth.clamp(o, 0, 1) : 0;
        going = Mth.clamp(tag.getByte("Going"), -1, 1);
        if (going < 0 && (level == null || !level.isClientSide)) going = 1; // whoever had it fold up has gone
        if (going == 0 && level != null && level.isClientSide && o >= 1) out = outBefore = 1;
    }
}
