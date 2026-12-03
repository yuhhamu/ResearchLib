package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.network.LockStatusSyncPacket;
import net.minecraft.client.Minecraft;

/**
 * Client-side cache of the last {@link LockStatusSyncPacket} received (design doc §28) - the
 * op-only "ロック状況テスト/警告表示ツール" snapshot for whichever player ran {@code /research
 * locks}. Mirrors {@link ClientResearchTreeData}'s "cache the last sync packet" pattern.
 */
public final class ClientLockStatusData {

    private static volatile LockStatusSyncPacket last;

    /** {@link LockStatusSyncPacket#handle} calls this: caches the snapshot and opens {@link ResearchLockStatusScreen}. */
    public static void applyAndOpenScreen(LockStatusSyncPacket packet) {
        last = packet;
        Minecraft.getInstance().setScreen(new ResearchLockStatusScreen());
    }

    /**
     * §81 (2026-10-31, レビュー「ワールド離脈時にクライアント static キャッシュがクリアされない」):
     * drops the cache, called from {@code ClientEventHandler}'s {@code LoggingOut} handler.
     *
     * <p>The snapshot names the recipes/items/actions of the world it was taken in, so it must not outlive that world - reopening the screen in the next one would list the previous world's locks as if they were current.</p>
     */
    public static void reset() {
        last = null;
    }

    public static LockStatusSyncPacket last() {
        return last;
    }

    private ClientLockStatusData() {
    }
}
