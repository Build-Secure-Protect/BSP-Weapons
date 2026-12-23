package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.parts.Augment;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * A Job Card (D645, D654, R1): a punch card written at the Weapon Fabricator with one of its jobs. In the Fabricator's CARD slot
 * it names the job the machine makes by itself. The job is the card's only data, under {@code Job}; cards of the same job
 * stack. A Blank Job Card is a plain item; this one is always written.
 */
public class JobCardItem extends Item {
    public static final String TAG = "Job";

    public JobCardItem(Properties properties) {
        super(properties);
    }

    /** A card written with {@code job}. */
    public ItemStack of(Job job) {
        ItemStack stack = new ItemStack(this);
        stack.getOrCreateTag().put(TAG, job.save());
        return stack;
    }

    /** The job a card names, or null for anything that is no Job Card or names none. */
    @Nullable
    public static Job jobOf(ItemStack stack) {
        if (!(stack.getItem() instanceof JobCardItem) || stack.getTag() == null || !stack.getTag().contains(TAG, 10)) return null;
        return Job.load(stack.getTag().getCompound(TAG));
    }

    /** Whether the stack is a Job Card, blank or written: what the Fabricator's CARD slot takes. */
    public static boolean isCard(ItemStack stack) {
        return stack.is(ModItems.BLANK_JOB_CARD.get()) || stack.getItem() instanceof JobCardItem;
    }

    /** "Job Card: Focused Barrel": the job's name as the Fabricator's screen gives it, a recipe's by what it makes ("Weapon Core IV"). */
    @Override
    public Component getName(ItemStack stack) {
        Job job = jobOf(stack);
        if (job == null) return super.getName(stack);
        net.minecraft.world.level.Level level = anyLevel();
        return Component.translatable("item." + BspWeapons.MODID + ".job_card.named", level == null ? nameOf(job) : com.mrgregles.bsp_weapons.fabricator.Fabricating.name(job, level));
    }

    /** What the card does, or that this server has no such job, and how it is made blank again (R8, D656). */
    @Override
    public void appendHoverText(ItemStack stack, @Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        boolean known = level == null || jobOf(stack) == null || com.mrgregles.bsp_weapons.fabricator.Fabricating.offered(jobOf(stack), level); // a card with nothing written, as recipe viewers show it, tells what cards do
        lines.add(known ? Component.translatable("tooltip." + BspWeapons.MODID + ".job_card").withStyle(net.minecraft.ChatFormatting.GRAY)
                : Component.translatable("tooltip." + BspWeapons.MODID + ".job_card_unknown").withStyle(net.minecraft.ChatFormatting.RED));
        lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".job_card_wipe").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** The level whose recipes name a recipe's job on this side: the server's, or the client's; null before either has one. */
    @Nullable
    private static net.minecraft.world.level.Level anyLevel() {
        try {
            if (net.minecraftforge.fml.loading.FMLEnvironment.dist.isDedicatedServer() || net.minecraftforge.fml.util.thread.EffectiveSide.get().isServer()) {
                net.minecraft.server.MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
                return server == null ? null : server.overworld();
            }
            return net.minecraftforge.common.util.LogicalSidedProvider.CLIENTWORLD.get(net.minecraftforge.fml.LogicalSide.CLIENT).orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A job's name with no level to hand: the part type's item, "<Augment> Chip", or an item that shares a recipe's id; else the id. */
    public static Component nameOf(Job job) {
        switch (job.kind()) {
            case PART -> {
                PartItem item = ModItems.part(job.id());
                return item == null ? Component.literal(job.id().toString()) : item.getDescription();
            }
            case CHIP -> {
                Augment a = WeaponData.augment(job.id());
                return a == null ? Component.literal(job.id().toString()) : Component.translatable("item." + BspWeapons.MODID + ".augment_chip.named", Component.translatable(a.nameKey()));
            }
            default -> {
                Item made = ForgeRegistries.ITEMS.getValue(job.id());
                return made == null || made == net.minecraft.world.item.Items.AIR ? Component.literal(job.id().toString()) : made.getDescription();
            }
        }
    }
}
