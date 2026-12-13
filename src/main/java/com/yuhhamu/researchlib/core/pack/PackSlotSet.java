package com.yuhhamu.researchlib.core.pack;

import com.mojang.datafixers.util.Either;
import com.yuhhamu.researchlib.core.data.PackSlotLayout;
import com.yuhhamu.researchlib.core.data.ResearchConversion;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

public final class PackSlotSet {

    public static final String GENERIC_PREFIX = "generic:";
    public static final String PACK_PREFIX = "pack:";

    public record SlotSpec(String key, Optional<ResourceLocation> conversion, boolean allowed) {
        public boolean generic() {
            return conversion.isEmpty();
        }
    }

    private final Runnable onChanged;
    private List<String> keys = List.of();
    private List<Optional<ResourceLocation>> conversions = List.of();
    private List<List<Either<ResourceLocation, TagKey<Item>>>> filters = List.of();
    private boolean[] allowed = new boolean[0];
    private List<ResourceLocation> acceptedIds = List.of();
    private ItemStackHandler handler;
    private LazyOptional<IItemHandler> cap;

    public PackSlotSet(Runnable onChanged) {
        this.onChanged = onChanged;
        this.handler = createHandler(0);
        this.cap = LazyOptional.of(this::prioritizedView);
    }

    public static String packKey(ResourceLocation id, int occurrence) {
        return PACK_PREFIX + id + "#" + occurrence;
    }

    public static List<SlotSpec> resolve(PackSlotLayout layout, List<ResourceLocation> candidates,
                                         Predicate<ResourceLocation> accepted) {
        List<SlotSpec> specs = new ArrayList<>();
        switch (layout.kind()) {
            case DEDICATED -> {
                for (ResourceLocation id : candidates) {
                    specs.add(new SlotSpec(packKey(id, 0), Optional.of(id), accepted.test(id)));
                }
            }
            case GENERIC -> {
                for (int i = 0; i < layout.genericCount(); i++) {
                    specs.add(new SlotSpec(GENERIC_PREFIX + i, Optional.empty(), true));
                }
            }
            case LIST -> {
                Map<ResourceLocation, Integer> seen = new HashMap<>();
                int generic = 0;
                for (Optional<ResourceLocation> entry : layout.entries()) {
                    if (entry.isEmpty()) {
                        specs.add(new SlotSpec(GENERIC_PREFIX + generic++, Optional.empty(), true));
                    } else {
                        ResourceLocation id = entry.get();
                        int n = seen.merge(id, 1, Integer::sum) - 1;
                        specs.add(new SlotSpec(packKey(id, n), entry, accepted.test(id)));
                    }
                }
            }
        }
        return specs;
    }

    public List<ItemStack> apply(List<SlotSpec> specs, List<ResourceLocation> accepted,
                                 Map<ResourceLocation, ResearchConversion> conversionMap) {
        List<String> newKeys = new ArrayList<>(specs.size());
        List<Optional<ResourceLocation>> newConversions = new ArrayList<>(specs.size());
        List<List<Either<ResourceLocation, TagKey<Item>>>> newFilters = new ArrayList<>(specs.size());
        boolean[] newAllowed = new boolean[specs.size()];
        List<Either<ResourceLocation, TagKey<Item>>> genericInputs = new ArrayList<>();
        for (ResourceLocation id : accepted) {
            ResearchConversion c = conversionMap.get(id);
            if (c != null) {
                genericInputs.add(c.input());
            }
        }
        for (int i = 0; i < specs.size(); i++) {
            SlotSpec spec = specs.get(i);
            newKeys.add(spec.key());
            newConversions.add(spec.conversion());
            if (spec.generic()) {
                newFilters.add(List.copyOf(genericInputs));
            } else {
                ResearchConversion c = conversionMap.get(spec.conversion().get());
                newFilters.add(c == null ? List.of() : List.of(c.input()));
            }
            newAllowed[i] = spec.allowed();
        }
        this.conversions = List.copyOf(newConversions);
        this.filters = List.copyOf(newFilters);
        this.allowed = newAllowed;
        this.acceptedIds = List.copyOf(accepted);
        if (newKeys.equals(keys) && handler.getSlots() == newKeys.size()) {
            return List.of();
        }
        ItemStackHandler fresh = createHandler(newKeys.size());
        List<ItemStack> homeless = new ArrayList<>();
        for (int oldIndex = 0; oldIndex < handler.getSlots(); oldIndex++) {
            ItemStack stack = handler.getStackInSlot(oldIndex);
            if (stack.isEmpty()) {
                continue;
            }
            int newIndex = oldIndex < keys.size() ? newKeys.indexOf(keys.get(oldIndex)) : -1;
            if (newIndex >= 0 && fresh.getStackInSlot(newIndex).isEmpty()) {
                fresh.setStackInSlot(newIndex, stack);
            } else {
                homeless.add(stack);
            }
        }
        this.keys = List.copyOf(newKeys);
        swapHandler(fresh);
        List<ItemStack> leftovers = new ArrayList<>();
        IItemHandler view = prioritizedView();
        for (ItemStack stack : homeless) {
            ItemStack rest = PackMenus.insertAll(view, stack);
            if (!rest.isEmpty()) {
                leftovers.add(rest);
            }
        }
        onChanged.run();
        return leftovers;
    }

    private void swapHandler(ItemStackHandler fresh) {
        this.handler = fresh;
        this.cap.invalidate();
        this.cap = LazyOptional.of(this::prioritizedView);
    }

    private ItemStackHandler createHandler(int size) {
        return new PackItemHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                onChanged.run();
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return PackSlotSet.this.isValid(slot, stack);
            }
        };
    }

    public boolean isValid(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        if (!isAllowed(slot) || slot >= filters.size()) {
            return false;
        }
        for (Either<ResourceLocation, TagKey<Item>> input : filters.get(slot)) {
            if (ResearchConversion.matches(input, stack)) {
                return true;
            }
        }
        return false;
    }

    public boolean isAllowed(int slot) {
        return slot >= 0 && slot < allowed.length && allowed[slot];
    }

    public boolean isGeneric(int slot) {
        return slot >= 0 && slot < conversions.size() && conversions.get(slot).isEmpty();
    }

    @Nullable
    public ResourceLocation dedicatedConversion(int slot) {
        return slot >= 0 && slot < conversions.size() ? conversions.get(slot).orElse(null) : null;
    }

    public List<ResourceLocation> acceptedIds() {
        return acceptedIds;
    }

    public List<String> keys() {
        return keys;
    }

    public int size() {
        return handler.getSlots();
    }

    public ItemStackHandler handler() {
        return handler;
    }

    public LazyOptional<IItemHandler> capability() {
        return cap;
    }

    public void invalidateCapability() {
        cap.invalidate();
    }

    @Nullable
    public List<Integer> findSlots(List<ResourceLocation> packIds, Map<ResourceLocation, ResearchConversion> conversionMap) {
        List<Integer> found = new ArrayList<>(packIds.size());
        Set<Integer> used = new HashSet<>();
        for (ResourceLocation packId : packIds) {
            ResearchConversion conversion = conversionMap.get(packId);
            if (conversion == null) {
                return null;
            }
            int hit = -1;
            for (int pass = 0; pass < 2 && hit < 0; pass++) {
                for (int i = 0; i < handler.getSlots(); i++) {
                    if (used.contains(i) || !isAllowed(i)) {
                        continue;
                    }
                    boolean dedicatedHere = packId.equals(dedicatedConversion(i));
                    if (pass == 0 ? !dedicatedHere : dedicatedHere) {
                        continue;
                    }
                    if (pass == 1 && !isGeneric(i)) {
                        continue;
                    }
                    if (conversion.matches(handler.getStackInSlot(i))) {
                        hit = i;
                        break;
                    }
                }
            }
            if (hit < 0) {
                return null;
            }
            used.add(hit);
            found.add(hit);
        }
        return found;
    }

    public List<ItemStack> contents() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                out.add(stack.copy());
            }
        }
        return out;
    }

    public IItemHandlerModifiable prioritizedView() {
        int n = handler.getSlots();
        int[] order = new int[n];
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (!isGeneric(i)) {
                order[k++] = i;
            }
        }
        for (int i = 0; i < n; i++) {
            if (isGeneric(i)) {
                order[k++] = i;
            }
        }
        ItemStackHandler h = handler;
        return new IItemHandlerModifiable() {
            private int map(int slot) {
                return slot >= 0 && slot < order.length && h == handler ? order[slot] : -1;
            }

            @Override
            public void setStackInSlot(int slot, ItemStack stack) {
                int s = map(slot);
                if (s >= 0) {
                    handler.setStackInSlot(s, stack);
                }
            }

            @Override
            public int getSlots() {
                return h == handler ? order.length : 0;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                int s = map(slot);
                return s >= 0 ? handler.getStackInSlot(s) : ItemStack.EMPTY;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                int s = map(slot);
                return s >= 0 ? handler.insertItem(s, stack, simulate) : stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                int s = map(slot);
                return s >= 0 ? handler.extractItem(s, amount, simulate) : ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                int s = map(slot);
                return s >= 0 ? handler.getSlotLimit(s) : 0;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                int s = map(slot);
                return s >= 0 && handler.isItemValid(s, stack);
            }
        };
    }

    public void writeClient(FriendlyByteBuf buf) {
        buf.writeVarInt(keys.size());
        for (int i = 0; i < keys.size(); i++) {
            buf.writeUtf(keys.get(i));
            buf.writeBoolean(isAllowed(i));
            buf.writeOptional(conversions.get(i), FriendlyByteBuf::writeResourceLocation);
            List<Either<ResourceLocation, TagKey<Item>>> f = filters.get(i);
            buf.writeVarInt(f.size());
            f.forEach(input -> ResearchConversion.writeInput(buf, input));
        }
        buf.writeVarInt(acceptedIds.size());
        acceptedIds.forEach(buf::writeResourceLocation);
    }

    public void readClient(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<String> newKeys = new ArrayList<>(n);
        List<Optional<ResourceLocation>> newConversions = new ArrayList<>(n);
        List<List<Either<ResourceLocation, TagKey<Item>>>> newFilters = new ArrayList<>(n);
        boolean[] newAllowed = new boolean[n];
        for (int i = 0; i < n; i++) {
            newKeys.add(buf.readUtf());
            newAllowed[i] = buf.readBoolean();
            newConversions.add(buf.readOptional(FriendlyByteBuf::readResourceLocation));
            int m = buf.readVarInt();
            List<Either<ResourceLocation, TagKey<Item>>> f = new ArrayList<>(m);
            for (int j = 0; j < m; j++) {
                f.add(ResearchConversion.readInput(buf));
            }
            newFilters.add(List.copyOf(f));
        }
        int a = buf.readVarInt();
        List<ResourceLocation> accepted = new ArrayList<>(a);
        for (int i = 0; i < a; i++) {
            accepted.add(buf.readResourceLocation());
        }
        this.keys = List.copyOf(newKeys);
        this.conversions = List.copyOf(newConversions);
        this.filters = List.copyOf(newFilters);
        this.allowed = newAllowed;
        this.acceptedIds = List.copyOf(accepted);
        if (handler.getSlots() != n) {
            swapHandler(createHandler(n));
        }
    }

    public void save(CompoundTag tag, String name) {
        CompoundTag own = new CompoundTag();
        ListTag keyTag = new ListTag();
        keys.forEach(k -> keyTag.add(StringTag.valueOf(k)));
        own.put("keys", keyTag);
        own.put("items", handler.serializeNBT());
        tag.put(name, own);
    }

    public boolean load(CompoundTag tag, String name) {
        if (!tag.contains(name, Tag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag own = tag.getCompound(name);
        ListTag keyTag = own.getList("keys", Tag.TAG_STRING);
        List<String> loaded = new ArrayList<>(keyTag.size());
        for (int i = 0; i < keyTag.size(); i++) {
            loaded.add(keyTag.getString(i));
        }
        loadRaw(loaded, own.getCompound("items"));
        return true;
    }

    public void loadRaw(List<String> loadedKeys, CompoundTag items) {
        ItemStackHandler fresh = createHandler(loadedKeys.size());
        fresh.deserializeNBT(items);
        if (fresh.getSlots() != loadedKeys.size()) {
            ItemStackHandler sized = createHandler(loadedKeys.size());
            for (int i = 0; i < Math.min(sized.getSlots(), fresh.getSlots()); i++) {
                sized.setStackInSlot(i, fresh.getStackInSlot(i));
            }
            fresh = sized;
        }
        this.keys = List.copyOf(loadedKeys);
        List<Optional<ResourceLocation>> conv = new ArrayList<>();
        for (String k : loadedKeys) {
            conv.add(conversionOfKey(k));
        }
        this.conversions = List.copyOf(conv);
        this.filters = new ArrayList<>(java.util.Collections.nCopies(loadedKeys.size(), List.of()));
        this.allowed = new boolean[loadedKeys.size()];
        swapHandler(fresh);
    }

    public static Optional<ResourceLocation> conversionOfKey(String key) {
        if (!key.startsWith(PACK_PREFIX)) {
            return Optional.empty();
        }
        String rest = key.substring(PACK_PREFIX.length());
        int hash = rest.lastIndexOf('#');
        return Optional.ofNullable(ResourceLocation.tryParse(hash >= 0 ? rest.substring(0, hash) : rest));
    }
}
