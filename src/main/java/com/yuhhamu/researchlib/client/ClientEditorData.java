package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.client.edit.EditSession;
import com.yuhhamu.researchlib.network.EditorSaveResultPacket;
import com.yuhhamu.researchlib.network.EditorSyncPacket;

/**
 * Client-side cache of the last {@link EditorSyncPacket} received - the in-game research tree
 * editor's data snapshot.
 *
 * <p>§82 (2026-12-03): the editor is no longer a screen of its own, so this class no longer opens
 * anything. The tree screen's edit mode asks for the data when it is switched on, and every packet
 * (the first response, and the refresh the server sends after each save) just lands in
 * {@link EditSession}, which the open tree screen and its popups read from.</p>
 */
public final class ClientEditorData {

    private static volatile EditorSyncPacket last;

    public static void apply(EditorSyncPacket packet) {
        last = packet;
        EditSession.onSync(packet);
    }

    public static void applySaveResult(EditorSaveResultPacket packet) {
        EditSession.onSaveResult(packet);
    }

    /**
     * §81 (2026-10-31, レビュー「ワールド離脈時にクライアント static キャッシュがクリアされない」):
     * drops the cache, called from {@code ClientEventHandler}'s {@code LoggingOut} handler.
     *
     * <p>The editor snapshot describes the datapack trees of one world; holding it past logout means a
     * later {@code last()} read hands the editor nodes that world no longer has. §82: the edit session's
     * own copy (and any save still queued) goes with it.</p>
     */
    public static void reset() {
        last = null;
        EditSession.reset();
    }

    public static EditorSyncPacket last() {
        return last;
    }

    private ClientEditorData() {
    }
}
