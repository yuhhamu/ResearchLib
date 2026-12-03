package com.yuhhamu.researchlib.client.edit;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.client.ResearchTreeScreen;
import com.yuhhamu.researchlib.network.EditorSaveResultPacket;
import com.yuhhamu.researchlib.network.EditorSyncPacket;
import com.yuhhamu.researchlib.network.NetworkHandler;
import com.yuhhamu.researchlib.network.RequestEditorDataPacket;
import com.yuhhamu.researchlib.network.SaveEditorDataPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * §82 (2026-12-03): the client-side state of the in-tree research editor (FTB Quests style).
 *
 * <p>The old editor kept a whole screen's worth of "unsaved drafts" and a Save button. The FTB Quests
 * editor does not - every action applies the moment it is made. This class is what makes that work on
 * top of the existing server pipeline ({@link SaveEditorDataPacket}: validate, write the editor
 * datapack, reload, resync the tree):</p>
 *
 * <ul>
 *   <li>{@link #drafts} is the canonical JSON of every node as the server last reported it
 *       ({@link EditorSyncPacket}), kept so an edit can start from the real thing - fields the editor has
 *       no widget for ({@code trigger}, {@code levels}, {@code reveals}, ...) round-trip untouched.</li>
 *   <li>{@link #submit} applies a change to {@link #drafts} <em>optimistically</em> and sends it. Two
 *       quick actions therefore compose correctly even though the server needs a datapack reload
 *       between them.</li>
 *   <li>Only one save is ever in flight. A second action made while a reload is running is merged
 *       into {@link #queuedUpserts} / {@link #queuedDeletes} and sent as one packet when the first
 *       result arrives - sending two overlapping saves would race two datapack reloads.</li>
 *   <li>After every result the full node set is requested again, so the optimistic copy is replaced
 *       by what the server actually kept (a rejected save simply snaps back).</li>
 * </ul>
 */
public final class EditSession {

    private static final Gson GSON = new Gson();
    private static final String DEFAULT_NAMESPACE = "research_lib";

    private static final Map<ResourceLocation, JsonObject> drafts = new LinkedHashMap<>();
    private static List<ResourceLocation> categories = List.of();
    private static List<ResourceLocation> currencies = List.of();
    private static boolean loaded;

    private static boolean inFlight;
    private static final Map<ResourceLocation, JsonObject> queuedUpserts = new LinkedHashMap<>();
    private static final Set<ResourceLocation> queuedDeletes = new LinkedHashSet<>();
    /** Ids we asked the server to delete; any still present after the next sync lives in a mod jar. */
    private static final Set<ResourceLocation> awaitingDeleteCheck = new LinkedHashSet<>();
    private static final Set<ResourceLocation> inFlightDeletes = new LinkedHashSet<>();

    private static int version;

    private static Component statusText = Component.empty();
    private static boolean statusError;
    private static long statusUntilMs;

    // ------------------------------------------------------------------ sync from server

    public static void onSync(EditorSyncPacket packet) {
        drafts.clear();
        for (EditorSyncPacket.NodeEntry entry : packet.nodes()) {
            try {
                JsonElement parsed = JsonParser.parseString(entry.json());
                if (parsed.isJsonObject()) {
                    drafts.put(entry.id(), parsed.getAsJsonObject());
                }
            } catch (RuntimeException ignored) {
                // A node the server could not even encode as JSON is simply not editable here.
            }
        }
        // Edits still waiting for their turn on the wire are not on the server yet; lay them back over
        // what it just reported so the screen never flickers back to the pre-edit state.
        for (Map.Entry<ResourceLocation, JsonObject> e : queuedUpserts.entrySet()) {
            drafts.put(e.getKey(), e.getValue());
        }
        for (ResourceLocation id : queuedDeletes) {
            drafts.remove(id);
        }
        categories = List.copyOf(packet.categories());
        currencies = List.copyOf(packet.currencies());
        loaded = true;
        version++;

        if (!awaitingDeleteCheck.isEmpty()) {
            List<ResourceLocation> stuck = new ArrayList<>();
            for (ResourceLocation id : awaitingDeleteCheck) {
                if (drafts.containsKey(id)) {
                    stuck.add(id);
                }
            }
            awaitingDeleteCheck.clear();
            if (!stuck.isEmpty()) {
                notify(Component.translatable("gui.research_lib.edit.delete_bundled", stuck.get(0).toString()), true);
            }
        }
    }

    public static void onSaveResult(EditorSaveResultPacket packet) {
        inFlight = false;
        if (packet.success()) {
            awaitingDeleteCheck.addAll(inFlightDeletes);
            // The server appends validation warnings (about OTHER, already-broken nodes) to its
            // "Saved N node(s)" line. They never block the save, but the author should still see them.
            int warnings = packet.message().indexOf("| warnings:");
            if (warnings >= 0) {
                notify(Component.literal(packet.message().substring(warnings + 2).trim()), true);
            }
        } else {
            notify(Component.translatable("gui.research_lib.edit.save_failed", packet.message()), true);
        }
        inFlightDeletes.clear();
        if (!queuedUpserts.isEmpty() || !queuedDeletes.isEmpty()) {
            flushQueue();
        } else if (!packet.success()) {
            // A successful save is followed by the server's own EditorSyncPacket; a refused one is not,
            // so ask for the real state to replace the optimistic copy that was just rejected.
            requestRefresh();
        }
    }

    public static void requestRefresh() {
        NetworkHandler.CHANNEL.sendToServer(new RequestEditorDataPacket());
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static boolean busy() {
        return inFlight || !queuedUpserts.isEmpty() || !queuedDeletes.isEmpty();
    }

    public static int version() {
        return version;
    }

    public static void reset() {
        drafts.clear();
        queuedUpserts.clear();
        queuedDeletes.clear();
        awaitingDeleteCheck.clear();
        inFlightDeletes.clear();
        categories = List.of();
        currencies = List.of();
        loaded = false;
        inFlight = false;
        version++;
    }

    // ------------------------------------------------------------------ read access

    public static boolean has(ResourceLocation id) {
        return drafts.containsKey(id);
    }

    /** A deep copy - callers mutate freely and hand the result back to {@link #submit}. */
    public static JsonObject copyOf(ResourceLocation id) {
        JsonObject node = drafts.get(id);
        return node == null ? null : node.deepCopy();
    }

    public static List<ResourceLocation> ids() {
        return List.copyOf(drafts.keySet());
    }

    public static List<ResourceLocation> categories() {
        return categories;
    }

    public static List<ResourceLocation> currencies() {
        return currencies;
    }

    // ------------------------------------------------------------------ editing actions

    /** Applies and sends one node. {@code id} must be a valid, already-normalised node id. */
    public static void submit(ResourceLocation id, JsonObject node) {
        submit(Map.of(id, node), List.of());
    }

    public static void submit(Map<ResourceLocation, JsonObject> upserts, List<ResourceLocation> deletes) {
        for (Map.Entry<ResourceLocation, JsonObject> e : upserts.entrySet()) {
            drafts.put(e.getKey(), e.getValue());
            queuedDeletes.remove(e.getKey());
            queuedUpserts.put(e.getKey(), e.getValue());
        }
        for (ResourceLocation id : deletes) {
            drafts.remove(id);
            queuedUpserts.remove(id);
            queuedDeletes.add(id);
        }
        version++;
        if (!inFlight) {
            flushQueue();
        }
    }

    private static void flushQueue() {
        if (queuedUpserts.isEmpty() && queuedDeletes.isEmpty()) {
            return;
        }
        List<EditorSyncPacket.NodeEntry> upserts = new ArrayList<>(queuedUpserts.size());
        for (Map.Entry<ResourceLocation, JsonObject> e : queuedUpserts.entrySet()) {
            upserts.add(new EditorSyncPacket.NodeEntry(e.getKey(), GSON.toJson(e.getValue())));
        }
        List<ResourceLocation> deletes = new ArrayList<>(queuedDeletes);
        inFlightDeletes.clear();
        inFlightDeletes.addAll(queuedDeletes);
        queuedUpserts.clear();
        queuedDeletes.clear();
        inFlight = true;
        NetworkHandler.CHANNEL.sendToServer(new SaveEditorDataPacket(upserts, deletes));
    }

    public static void setPosition(ResourceLocation id, int x, int y) {
        JsonObject node = copyOf(id);
        if (node == null) {
            return;
        }
        JsonObject pos = new JsonObject();
        pos.addProperty("x", x);
        pos.addProperty("y", y);
        node.add("position", pos);
        submit(id, node);
    }

    public static void clearPosition(ResourceLocation id) {
        JsonObject node = copyOf(id);
        if (node == null || !node.has("position")) {
            return;
        }
        node.remove("position");
        submit(id, node);
    }

    /** Creates a node at tree slot ({@code x}, {@code y}) and returns its id. */
    public static ResourceLocation createNode(int x, int y, ResourceLocation category) {
        ResourceLocation id = freshId("new_node", true);
        JsonObject node = new JsonObject();
        JsonObject display = new JsonObject();
        display.addProperty("title", Component.translatable("gui.research_lib.edit.new_node_title").getString());
        display.addProperty("icon", "minecraft:book");
        display.addProperty("category", (category != null ? category : defaultCategory()).toString());
        node.add("display", display);
        JsonObject pos = new JsonObject();
        pos.addProperty("x", x);
        pos.addProperty("y", y);
        node.add("position", pos);
        submit(id, node);
        return id;
    }

    /** Copies {@code source} one slot to the right; returns the new id, or null if the source is unknown. */
    public static ResourceLocation duplicate(ResourceLocation source, int slotX, int slotY) {
        JsonObject copy = copyOf(source);
        if (copy == null) {
            return null;
        }
        ResourceLocation id = freshId(source.getPath().replaceAll("_copy(_\\d+)?$", "") + "_copy", false);
        JsonObject pos = new JsonObject();
        pos.addProperty("x", slotX);
        pos.addProperty("y", slotY);
        copy.add("position", pos);
        submit(id, copy);
        return id;
    }

    /**
     * Deletes {@code id} and strips it from every other node's {@code prerequisites} in the same save
     * (a dangling prerequisite would fail validation and refuse the whole save).
     */
    public static void delete(ResourceLocation id) {
        Map<ResourceLocation, JsonObject> upserts = new LinkedHashMap<>();
        String text = id.toString();
        for (Map.Entry<ResourceLocation, JsonObject> e : drafts.entrySet()) {
            if (e.getKey().equals(id)) {
                continue;
            }
            JsonObject node = e.getValue();
            if (!node.has("prerequisites") || !node.get("prerequisites").isJsonArray()) {
                continue;
            }
            JsonArray kept = new JsonArray();
            boolean dropped = false;
            for (JsonElement el : node.getAsJsonArray("prerequisites")) {
                if (el.isJsonPrimitive() && text.equals(el.getAsString())) {
                    dropped = true;
                } else {
                    kept.add(el);
                }
            }
            if (dropped) {
                JsonObject copy = node.deepCopy();
                if (kept.size() == 0) {
                    copy.remove("prerequisites");
                } else {
                    copy.add("prerequisites", kept);
                }
                upserts.put(e.getKey(), copy);
            }
        }
        submit(upserts, List.of(id));
    }

    /** Adds {@code prerequisite} to {@code node}'s list, or removes it if already present. */
    public static void togglePrerequisite(ResourceLocation node, ResourceLocation prerequisite) {
        if (node.equals(prerequisite)) {
            notify(Component.translatable("gui.research_lib.edit.self_prerequisite"), true);
            return;
        }
        JsonObject copy = copyOf(node);
        if (copy == null) {
            return;
        }
        List<String> list = new ArrayList<>();
        if (copy.has("prerequisites") && copy.get("prerequisites").isJsonArray()) {
            for (JsonElement el : copy.getAsJsonArray("prerequisites")) {
                if (el.isJsonPrimitive()) {
                    list.add(el.getAsString());
                }
            }
        }
        String text = prerequisite.toString();
        if (!list.remove(text)) {
            list.add(text);
        }
        JsonArray arr = new JsonArray();
        list.forEach(arr::add);
        if (arr.size() == 0) {
            copy.remove("prerequisites");
        } else {
            copy.add("prerequisites", arr);
        }
        submit(node, copy);
    }

    public static boolean hasPrerequisite(ResourceLocation node, ResourceLocation prerequisite) {
        JsonObject json = drafts.get(node);
        if (json == null || !json.has("prerequisites") || !json.get("prerequisites").isJsonArray()) {
            return false;
        }
        for (JsonElement el : json.getAsJsonArray("prerequisites")) {
            if (el.isJsonPrimitive() && prerequisite.toString().equals(el.getAsString())) {
                return true;
            }
        }
        return false;
    }

    /** The category of {@code id}, or null if the node or its category is unknown. */
    public static ResourceLocation categoryOf(ResourceLocation id) {
        JsonObject json = drafts.get(id);
        if (json == null || !json.has("display") || !json.get("display").isJsonObject()) {
            return null;
        }
        JsonObject display = json.getAsJsonObject("display");
        if (!display.has("category") || !display.get("category").isJsonPrimitive()) {
            return null;
        }
        return ResourceLocation.tryParse(display.get("category").getAsString());
    }

    public static boolean hasPosition(ResourceLocation id) {
        JsonObject json = drafts.get(id);
        return json != null && json.has("position") && json.get("position").isJsonObject();
    }

    /** {@code numberFirst}: "new_node" -> new_node_1, new_node_2; otherwise "x_copy" -> x_copy, x_copy_2. */
    private static ResourceLocation freshId(String base, boolean numberFirst) {
        ResourceLocation candidate;
        int i = numberFirst ? 1 : 0;
        do {
            String path = (!numberFirst && i == 0) ? base : base + "_" + (i == 0 ? 1 : i + (numberFirst ? 0 : 1));
            candidate = new ResourceLocation(DEFAULT_NAMESPACE, path);
            i++;
        } while (drafts.containsKey(candidate) || ClientResearchTreeData.node(candidate) != null
                || queuedDeletes.contains(candidate) || inFlightDeletes.contains(candidate));
        return candidate;
    }

    private static ResourceLocation defaultCategory() {
        return categories.isEmpty() ? new ResourceLocation(DEFAULT_NAMESPACE, "main") : categories.get(0);
    }

    // ------------------------------------------------------------------ status line

    public static void notify(Component text, boolean error) {
        statusText = text;
        statusError = error;
        statusUntilMs = System.currentTimeMillis() + 5000L;
        if (Minecraft.getInstance().screen instanceof ResearchTreeScreen tree) {
            tree.showNotice(text);
        }
    }

    /** Draws the last status line, centred on {@code centerX}, for the edit-family child screens. */
    public static void renderStatus(GuiGraphics graphics, Font font, int centerX, int y) {
        if (System.currentTimeMillis() > statusUntilMs || statusText.getString().isEmpty()) {
            return;
        }
        String text = statusText.getString();
        // The line is centred on the given x, so the room to either side is whatever the nearer screen
        // edge leaves; a longer message is cut with an ellipsis instead of running off the window.
        int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int room = 2 * Math.min(centerX, screenWidth - centerX) - 8;
        if (room > 16 && font.width(text) > room) {
            text = font.plainSubstrByWidth(text, room - font.width("...")) + "...";
        }
        int w = font.width(text);
        graphics.drawString(font, text, centerX - w / 2, y, statusError ? 0xFFFF7070 : 0xFF90E090, true);
    }

    public static Set<ResourceLocation> unmodifiableIds() {
        return Collections.unmodifiableSet(drafts.keySet());
    }

    private EditSession() {
    }
}
