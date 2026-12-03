package com.yuhhamu.researchlib.core.pack;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * §84 (2026-12-03, ユーザー要望「サイエンスパックだけ案2でスタックするようにしましょう。研究所内部に
 * 取り込んで消費する形から、スタックの先頭から耐久を減少させて消費する形にします」): the partly-used
 * science pack.
 *
 * <p><b>Model (案2, Factorio's own).</b> One pack is worth exactly one research unit (one
 * simultaneous consumption of every required pack, {@code ResearchWork#unitWork}). A stack carries
 * at most ONE partly-used pack - its top - and every other pack in it is whole. The used fraction of
 * that top pack is stored in {@link #TAG} as parts per {@link #SCALE}. When it reaches a whole pack,
 * the stack shrinks by one and the wear carries over onto the next pack. Because the fraction is a
 * fraction of a <em>unit</em>, not of a node's work, a half-used pack is half a pack for every node
 * - which is what lets wear survive a research switch (§75's prepaid charge was forfeit there).</p>
 *
 * <p><b>Why not vanilla {@code Damage}.</b> A damageable item is forced to a stack size of 1, can't
 * stack once damaged, and becomes eligible for Unbreaking/Mending, anvil and crafting-grid repair.
 * Our own tag is invisible to all of that, and the durability bar is drawn by
 * {@code PackWearDecorator} instead. It is item-agnostic on purpose: a {@code research_conversion}
 * may name any item (another mod's pack, a vanilla item), and the tag works on all of them.</p>
 *
 * <p><b>The nonce.</b> Every write of a partial value gets a fresh random {@code Id}. Two partial
 * stacks therefore never carry identical NBT, so code that merges by "same item, same tags" (vanilla
 * containers, other mods, AE2) never folds one partial pack into another and loses its wear. Only
 * our own handlers merge partial stacks, and they add the wear up correctly ({@link #merged}).
 * Anything that merely <em>copies</em> a partial stack can only duplicate the wear - the player
 * loses, never gains.</p>
 */
public final class PackWear {

    /** Root NBT key holding {@code {Wear:int, Id:long}}. */
    public static final String TAG = "research_lib_pack_wear";
    /** Parts per whole pack. */
    public static final int SCALE = 1_000_000;

    private static final String WEAR = "Wear";
    private static final String ID = "Id";

    private PackWear() {
    }

    /** Used fraction of the top pack, in parts per {@link #SCALE}; 0 for a whole (or empty) stack. */
    public static int get(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG, Tag.TAG_COMPOUND)) {
            return 0;
        }
        int wear = tag.getCompound(TAG).getInt(WEAR);
        return Math.max(0, Math.min(SCALE - 1, wear));
    }

    public static boolean has(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TAG);
    }

    /** Sets the top pack's wear (0 removes the tag entirely, so a whole stack is plain NBT again). */
    public static void set(ItemStack stack, int wear) {
        if (wear <= 0 || stack.isEmpty()) {
            clear(stack);
            return;
        }
        CompoundTag entry = new CompoundTag();
        entry.putInt(WEAR, Math.min(SCALE - 1, wear));
        entry.putLong(ID, ThreadLocalRandom.current().nextLong());
        stack.getOrCreateTag().put(TAG, entry);
    }

    public static void clear(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG)) {
            tag.remove(TAG);
            if (tag.isEmpty()) {
                stack.setTag(null);
            }
        }
    }

    /** {@code stack} with the wear removed - the "whole packs" part of a split. Mutates and returns it. */
    public static ItemStack withoutWear(ItemStack stack) {
        clear(stack);
        return stack;
    }

    /** What is left in the stack, in parts per {@link #SCALE} ({@code count × SCALE − wear}). */
    public static long remaining(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0L;
        }
        return (long) stack.getCount() * SCALE - get(stack);
    }

    /** Fraction of the top pack still left, 0..1 - what the durability bar shows. */
    public static float topRemainingFraction(ItemStack stack) {
        return 1.0F - get(stack) / (float) SCALE;
    }

    /** How much research work the stack can still pay for at {@code unitWork} per pack (rounded down). */
    public static long availableWork(ItemStack stack, long unitWork) {
        if (unitWork <= 0) {
            return 0L;
        }
        long remaining = remaining(stack);
        if (remaining > Long.MAX_VALUE / unitWork) {
            return Long.MAX_VALUE / 4; // astronomically large: never the limiting factor
        }
        return remaining * unitWork / SCALE;
    }

    /** Wear that {@code work} costs at {@code unitWork} per pack - rounded UP, so a pack never pays
     * for less than the work it was credited with. */
    public static long wearFor(long work, long unitWork) {
        if (work <= 0 || unitWork <= 0) {
            return 0L;
        }
        return (work * SCALE + unitWork - 1) / unitWork;
    }

    /**
     * Uses up {@code wearDelta} from the top of {@code stack}: whole packs that run out leave the
     * stack, the remainder is written onto the new top. Returns the resulting stack (a new instance;
     * {@link ItemStack#EMPTY} when everything ran out).
     */
    public static ItemStack consume(ItemStack stack, long wearDelta) {
        if (stack.isEmpty() || wearDelta <= 0) {
            return stack;
        }
        long total = get(stack) + wearDelta;
        long used = total / SCALE;
        if (used >= stack.getCount()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = stack.copy();
        result.setCount(stack.getCount() - (int) used);
        set(result, (int) (total - used * SCALE));
        return result;
    }

    /** Same pack, same NBT apart from the wear, compatible capabilities. */
    public static boolean sameIgnoringWear(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty() || !ItemStack.isSameItem(a, b)) {
            return false;
        }
        if (!has(a) && !has(b)) {
            return ItemStack.isSameItemSameTags(a, b);
        }
        return Objects.equals(stripped(a), stripped(b)) && a.areCapsCompatible(b);
    }

    /**
     * {@code dest} with ALL of {@code src} added (the caller has already checked the count fits).
     * The two wears add up; a whole pack's worth of wear costs one pack.
     */
    public static ItemStack merged(ItemStack dest, ItemStack src) {
        long wear = (long) get(dest) + get(src);
        int count = dest.getCount() + src.getCount();
        if (wear >= SCALE) {
            wear -= SCALE;
            count -= 1;
        }
        ItemStack result = dest.copy();
        clear(result);
        if (count <= 0) {
            return ItemStack.EMPTY;
        }
        result.setCount(count);
        set(result, (int) wear);
        return result;
    }

    private static CompoundTag stripped(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return null;
        }
        CompoundTag copy = tag.copy();
        copy.remove(TAG);
        return copy.isEmpty() ? null : copy;
    }
}
