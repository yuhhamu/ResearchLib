package com.yuhhamu.researchlib.core.compat.generic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.yuhhamu.researchlib.ResearchLib;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraftforge.event.AddPackFindersEvent;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class GenericMachineTrackingPack implements PackResources {

    private static final String ID = "research_lib_modded_machines";
    private static final String NAMESPACE = "whoputitthere";
    private static final ResourceLocation TAG_FILE = new ResourceLocation(NAMESPACE, "tags/blocks/tracked.json");
    private static final Set<String> SKIPPED = Set.of("minecraft", ResearchLib.MODID);

    private byte[] tagJson;

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) {
            return;
        }
        Pack pack = Pack.readMetaAndCreate(ID, Component.literal("ResearchLib: placers of modded machines"), true,
                id -> new GenericMachineTrackingPack(), PackType.SERVER_DATA, Pack.Position.TOP, PackSource.BUILT_IN);
        if (pack != null) {
            event.addRepositorySource(consumer -> consumer.accept(pack));
        }
    }

    static List<String> trackedBlocks() {
        List<String> ids = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof EntityBlock)) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!SKIPPED.contains(id.getNamespace())) {
                ids.add(id.toString());
            }
        }
        ids.sort(String::compareTo);
        return ids;
    }

    private synchronized byte[] tagJson() {
        if (tagJson == null) {
            JsonObject root = new JsonObject();
            root.addProperty("replace", false);
            JsonArray values = new JsonArray();
            for (String id : trackedBlocks()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("id", id);
                entry.addProperty("required", false);
                values.add(entry);
            }
            root.add("values", values);
            tagJson = root.toString().getBytes(StandardCharsets.UTF_8);
        }
        return tagJson;
    }

    private IoSupplier<InputStream> tagSupplier() {
        return () -> new ByteArrayInputStream(tagJson());
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        return type == PackType.SERVER_DATA && TAG_FILE.equals(location) ? tagSupplier() : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type == PackType.SERVER_DATA && NAMESPACE.equals(namespace)
                && (TAG_FILE.getPath().startsWith(path + "/") || TAG_FILE.getPath().equals(path))) {
            output.accept(TAG_FILE, tagSupplier());
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA ? Set.of(NAMESPACE) : Set.of();
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
        if (serializer == PackMetadataSection.TYPE) {
            return (T) new PackMetadataSection(Component.literal("ResearchLib: placers of modded machines"),
                    SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
        }
        return null;
    }

    @Override
    public String packId() {
        return ID;
    }

    @Override
    public void close() {
    }
}
