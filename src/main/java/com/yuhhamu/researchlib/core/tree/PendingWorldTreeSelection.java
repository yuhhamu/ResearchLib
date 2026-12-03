package com.yuhhamu.researchlib.core.tree;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Carries the player's checkbox choices from the (client-only) world-creation tree-selection
 * screen ({@code client.ResearchTreeSelectionScreen}, §13.5) across into the freshly-started
 * integrated server, where {@code ModEventHandler#onServerStarting} writes them into that world's
 * {@link ResearchTreeSelectionSavedData} exactly once (§13.1/§13.4). A plain static holder works
 * here because singleplayer's integrated server runs in the very same JVM/process as the client
 * that showed the screen - there is no networking involved, no packet, no serialization.
 *
 * <p>Deliberately NOT placed under the {@code client} package despite only ever being *written* to
 * by client code: {@code ModEventHandler} (which must stay safely loadable on a dedicated server,
 * see the dist-guarding discussion in {@code ResearchLib}'s constructor) reads it directly on every
 * server start, and this class itself has zero client-only API references (no {@code Minecraft}, no
 * {@code Screen}, nothing under {@code net.minecraft.client}), so it is equally safe to load on a
 * dedicated server - it will simply always be empty there, since nothing on a dedicated server ever
 * calls {@link #set}.</p>
 *
 * <p>An empty map here is indistinguishable from "the player never opened the tab at all", and both
 * cases correctly result in nothing being written to {@link ResearchTreeSelectionSavedData}, letting
 * the world fall through to §13.5's confirmed "skipped the tab" behavior (each tree resolves to its
 * own {@code research_tree} {@code default_enabled}, force config still applies via {@link
 * ResearchTreeState}'s normal §13.9 live evaluation - this class has no say over that). See also
 * {@code client.WorldCreationTreeSelectionHandler} for the "discard on returning to the title/
 * select-world screen" abandoned-creation-attempt cleanup, which keeps a choice made while
 * configuring one (possibly later cancelled) world from leaking into an unrelated later one.</p>
 */
public final class PendingWorldTreeSelection {

    private static final Map<ResourceLocation, Boolean> CHOICES = new LinkedHashMap<>();

    /** The in-progress choice for {@code treeId}, or {@code fallbackIfUntouched} if never set. */
    public static boolean isChecked(ResourceLocation treeId, boolean fallbackIfUntouched) {
        return CHOICES.getOrDefault(treeId, fallbackIfUntouched);
    }

    public static void set(ResourceLocation treeId, boolean enabled) {
        CHOICES.put(treeId, enabled);
    }

    public static boolean hasPending() {
        return !CHOICES.isEmpty();
    }

    /** Called once by {@code ModEventHandler} on a fresh world's first start; leaves nothing behind. */
    public static Map<ResourceLocation, Boolean> consume() {
        Map<ResourceLocation, Boolean> copy = Map.copyOf(CHOICES);
        CHOICES.clear();
        return copy;
    }

    /** Called when the player backs out of world creation entirely (title screen / world list). */
    public static void discardInProgress() {
        CHOICES.clear();
    }

    private PendingWorldTreeSelection() {
    }
}
