package com.yuhhamu.researchlib.network;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.data.ResearchNodeEditorValidator;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.network.NetworkEvent;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * C2S: the in-game research tree editor's "保存" action. Carries every node the client's draft
 * state considers added/changed ({@link #upserts()}, id + canonical {@code ResearchNode.CODEC}
 * JSON text - same shape as {@link EditorSyncPacket.NodeEntry}) plus every node id the client
 * marked for deletion ({@link #deletes()}).
 *
 * <p>Server-side flow (design doc: "循環参照検出・dangling reference検証ロジックを保存前
 * バリデーションとして再利用し、問題があれば保存を中断してエラー表示する"):</p>
 * <ol>
 *   <li>independently re-check {@code hasPermissions(2)} (same reasoning as every other editor
 *       packet handler in this package - never trust the command tree's {@code .requires(...)}
 *       from a raw packet handler)</li>
 *   <li>parse every upsert's JSON via {@link ResearchNode#CODEC} - a parse failure aborts the
 *       entire save (all-or-nothing) before anything is written to disk</li>
 *   <li>build the node map the save would produce (currently-loaded nodes with upserts applied and
 *       deletes removed) and run {@link ResearchNodeEditorValidator} against it - any error
 *       (dangling prerequisite/cost/category reference, or a prerequisite cycle) also aborts the
 *       entire save before anything is written</li>
 *   <li>only once both checks pass: write/delete the affected {@code research_node} JSON files
 *       under a dedicated world datapack ({@value #EDITOR_PACK_ID}, design doc: "新規作成ノードは
 *       ひとまずresearch_lib名前空間で書き込んでよい") and kick a datapack reload (vanilla's own
 *       {@code /reload} mechanism: {@link PackRepository#reload()} + {@link
 *       MinecraftServer#reloadResources})</li>
 * </ol>
 *
 * <p><b>Known limitation (no jar-rewriting capability):</b> this can only ever truly delete a node
 * that the editor itself previously created under {@value #EDITOR_PACK_ID} - a node bundled inside
 * the mod's own jar (any of the sample nodes shipped with ResearchLib) cannot be removed by a
 * running server, since that would require rewriting the jar the JVM currently has open as a
 * classloader resource. Deleting such a node is a silent no-op: the file simply doesn't exist under
 * {@value #EDITOR_PACK_ID} to begin with, and the node reappears after the reload this packet
 * triggers.</p>
 *
 * <p><b>§81 (2026-10-31, レビュー指摘のまとめ):</b> 上記の流れに次のガードが入った。
 * <ul>
 *   <li>{@link #decode} は件数を自分で読んで上限検証する（権限判定前の無制限 {@code readList} による OOM 対策）</li>
 *   <li>id の {@code ..}/空セグメントを拒否し、書き込み先パスがエディタパック配下であることを検証する（パストラバーサル）</li>
 *   <li>同じ id が upserts と deletes の両方にある保存は検証エラーにする（以前は後勝ちでノードが消えていた）</li>
 *   <li>厳格検査の対象は upserts のノードだけ。既存ノード起因の問題は警告として結果メッセージに添える</li>
 *   <li>配列形式（{@code conditions}、§13.7）の research_node ファイルは上書き禁止（読み取り専用）</li>
 *   <li>書き込みは all-or-nothing（失敗時に巻き戻す）</li>
 * </ul></p>
 */
public record SaveEditorDataPacket(List<EditorSyncPacket.NodeEntry> upserts, List<ResourceLocation> deletes) {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String EDITOR_PACK_ID = "research_lib_editor";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /**
     * §81 (2026-10-31, レビュー「権限チェック前の無制限 readList → 一般プレイヤーからOOM」): C2S なので
     * ここの上限はセキュリティ境界そのもの。{@link #decode} は Netty スレッドで {@code hasPermissions(2)} 判定より
     * 前に走るため、op でない改造クライアントでもここを通る。実用上の編集規模（一度の保存で書き換わるノード数）を
     * 超える値はその場で {@code DecoderException} にする。
     */
    private static final int MAX_UPSERTS = 512;
    /** §81: 削除ID数の上限（上と同じ理由）。 */
    private static final int MAX_DELETES = 512;

    public static void encode(SaveEditorDataPacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.upserts, (b, n) -> {
            b.writeResourceLocation(n.id());
            b.writeUtf(n.json(), EditorSyncPacket.MAX_NODE_JSON_CHARS);
        });
        buf.writeCollection(packet.deletes, FriendlyByteBuf::writeResourceLocation);
    }

    public static SaveEditorDataPacket decode(FriendlyByteBuf buf) {
        // §81: readList を使わず件数を自分で検証する理由は {@link EditorSyncPacket#readCapped} の javadoc 参照。
        List<EditorSyncPacket.NodeEntry> upserts = EditorSyncPacket.readCapped(buf, MAX_UPSERTS, "editor save upserts",
                b -> new EditorSyncPacket.NodeEntry(b.readResourceLocation(), b.readUtf(EditorSyncPacket.MAX_NODE_JSON_CHARS)));
        List<ResourceLocation> deletes = EditorSyncPacket.readCapped(buf, MAX_DELETES, "editor save deletes",
                FriendlyByteBuf::readResourceLocation);
        return new SaveEditorDataPacket(upserts, deletes);
    }

    public static void handle(SaveEditorDataPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || !player.hasPermissions(2)) {
                return;
            }
            handleOnServerThread(packet, player);
        });
        ctx.get().setPacketHandled(true);
    }

    private static void handleOnServerThread(SaveEditorDataPacket packet, ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }

        // Step 0 (§81): id 自体の健全性と、upsert/delete の矛盾を先に落とす。ここを通すまでディスクを一切触らない。
        List<String> preErrors = new ArrayList<>();
        Set<ResourceLocation> upsertIds = new LinkedHashSet<>();
        for (EditorSyncPacket.NodeEntry entry : packet.upserts()) {
            String unsafe = ResearchNodeEditorValidator.unsafeIdReason(entry.id());
            if (unsafe != null) {
                // §81 (レビュー3班が指摘したパストラバーサル): ResourceLocation の path は '/' と '.' を、namespace は
                // '.' を許すので research_lib:../../../../ops のような id が成立する。書き込みパスの検証
                // ({@link #requireInsidePack}) と二重で弾く。
                preErrors.add(entry.id() + ": unsafe node id - " + unsafe);
            }
            if (!upsertIds.add(entry.id())) {
                preErrors.add(entry.id() + ": listed twice in the same save");
            }
        }
        for (ResourceLocation deleted : packet.deletes()) {
            String unsafe = ResearchNodeEditorValidator.unsafeIdReason(deleted);
            if (unsafe != null) {
                preErrors.add(deleted + ": unsafe node id - " + unsafe);
            }
        }
        // §81 (レビュー「ノードを削除して「新規」を押すと同じIDが upsert と delete の両方に入る」):
        // writeFiles は書いてから消す（後勝ち）ので、この状態だと 「Saved 1 node(s), deleted 1」と成功表示しながら
        // ノードが消える。どちらを優先するかはクライアントの意図次第なので、推測せず検証エラーにする。
        for (ResourceLocation deleted : packet.deletes()) {
            if (upsertIds.contains(deleted)) {
                preErrors.add(deleted + ": appears in both the saved and the deleted set");
            }
        }
        if (!preErrors.isEmpty()) {
            fail(player, String.join("; ", preErrors));
            return;
        }

        // Step 1: parse every upsert's JSON. Any failure aborts the whole save before touching disk.
        Map<ResourceLocation, ResearchNode> parsed = new HashMap<>();
        for (EditorSyncPacket.NodeEntry entry : packet.upserts()) {
            JsonElement element;
            try {
                element = JsonParser.parseString(entry.json());
            } catch (RuntimeException e) {
                fail(player, entry.id() + ": invalid JSON (" + e.getMessage() + ")");
                return;
            }
            DataResult<ResearchNode> result = ResearchNode.CODEC.parse(JsonOps.INSTANCE, element);
            StringBuilder errMsg = new StringBuilder();
            var maybeNode = result.resultOrPartial(errMsg::append);
            if (maybeNode.isEmpty()) {
                fail(player, entry.id() + ": " + errMsg);
                return;
            }
            parsed.put(entry.id(), maybeNode.get());
        }

        // Step 1b (§81, レビュー「エディタ保存が条件付きノード(conditions)を破壊する」): 配列形式の
        // research_node ファイル（§13.7）はリロードリスナが選択後の1バリアントしか返さないため、それをそのまま書き戻すと
        // conditions が消え、AE2未導入でも ae2: を参照するノードが無条件ロードされる。読み取り専用として扱い、
        // 上書きを求められたら保存全体を中断する（クライアント側の読み取り専用表示には EditorSyncPacket の
        // フラグ追加が必要で、それは NetworkHandler の変更を伴うため別記で報告）。
        List<String> conditionalBlocked = new ArrayList<>();
        for (ResourceLocation id : upsertIds) {
            if (isConditionalVariantFile(server, id)) {
                conditionalBlocked.add(id.toString());
            }
        }
        // §96: a node defined in a KubeJS script is rebuilt from that script on every reload, so an
        // editor file for it would never take effect. Point the operator at the script instead.
        List<String> scriptBlocked = new ArrayList<>();
        for (ResourceLocation id : upsertIds) {
            if (com.yuhhamu.researchlib.core.spec.ScriptDefinitions.isScriptNode(id)) {
                scriptBlocked.add(id.toString());
            }
        }
        for (ResourceLocation deleted : packet.deletes()) {
            if (com.yuhhamu.researchlib.core.spec.ScriptDefinitions.isScriptNode(deleted)) {
                scriptBlocked.add(deleted.toString());
            }
        }
        if (!scriptBlocked.isEmpty()) {
            fail(player, "defined in a KubeJS script (ResearchLibEvents.define), edit the script instead: "
                    + String.join(", ", scriptBlocked));
            return;
        }
        if (!conditionalBlocked.isEmpty()) {
            fail(player, "read-only (conditional/array-form research_node file, see design doc §13.7): "
                    + String.join(", ", conditionalBlocked));
            return;
        }

        // Step 1c (§82): a node that ships inside a mod or another datapack cannot be deleted from here -
        // removing the editor file would only bring the bundled copy back after the reload. Refuse the
        // whole save up front: the editor strips the deleted id from other nodes' prerequisites in the
        // same save, and letting those edits through would leave the bundled node with a lost link.
        List<String> bundledBlocked = new ArrayList<>();
        for (ResourceLocation deleted : packet.deletes()) {
            if (isBundledNode(server, deleted)) {
                bundledBlocked.add(deleted.toString());
            }
        }
        if (!bundledBlocked.isEmpty()) {
            fail(player, "bundled with a mod or datapack, cannot delete: " + String.join(", ", bundledBlocked));
            return;
        }

        // Step 2: build the merged node map the save would produce and validate it.
        Map<ResourceLocation, ResearchNode> base = ResearchDataManager.nodes();
        Map<ResourceLocation, ResearchNode> merged = new HashMap<>(base);
        merged.putAll(parsed);
        for (ResourceLocation deleted : packet.deletes()) {
            merged.remove(deleted);
        }
        // §81: 厳格検査は upserts に含まれるノードのみ。既存ノード起因の dangling 参照は警告扱いにする
        // （ランタイムはそれを WARN で許容しているので §13.2、そういうデータは普通に存在しうる）。
        ResearchNodeEditorValidator.Result validation = ResearchNodeEditorValidator.validate(
                merged, base, upsertIds, ResearchDataManager.currencies(), ResearchDataManager.trees());
        if (!validation.success()) {
            fail(player, String.join("; ", validation.errors()));
            return;
        }

        // Step 3: only now write to disk and kick a reload.
        try {
            writeFiles(server, packet, parsed);
        } catch (IOException e) {
            LOGGER.error("research_lib: editor save failed while writing datapack files", e);
            fail(player, "Failed to write files: " + e.getMessage());
            return;
        }

        PackRepository repo = server.getPackRepository();
        repo.reload();
        List<String> selected = new ArrayList<>(new LinkedHashSet<>(repo.getSelectedIds()));
        // §95: the editor pack always goes last (= highest priority). It used to be appended only when it
        // was not selected yet, so a world datapack enabled after it that defines the same node kept
        // winning and an edit "saved" fine but never took effect (seen in-game: a fire_event added in the
        // editor did not fire because the node's own datapack sat above research_lib_editor).
        selected.removeIf(id -> id.contains(EDITOR_PACK_ID));
        for (String id : repo.getAvailableIds()) {
            if (id.contains(EDITOR_PACK_ID)) {
                selected.add(id);
            }
        }
        server.reloadResources(selected).thenRun(() -> server.execute(() -> {
            NetworkHandler.broadcastTreeSync(server);
            NetworkHandler.sendEditorSaveResult(player, new EditorSaveResultPacket(true, truncate(
                    "Saved " + packet.upserts().size() + " node(s)"
                            + (packet.deletes().isEmpty() ? "" : ", deleted " + packet.deletes().size())
                            // §81: 既存ノード起因の問題は保存を止めず、ここに添えてユーザーに見せる。
                            + (validation.warnings().isEmpty() ? "" : " | warnings: " + String.join("; ", validation.warnings())))));
            NetworkHandler.sendEditorSync(player, NetworkHandler.buildEditorSyncPacket());
        })).exceptionally(throwable -> {
            LOGGER.error("research_lib: editor save datapack reload failed", throwable);
            server.execute(() -> NetworkHandler.sendEditorSaveResult(player,
                    new EditorSaveResultPacket(false, "Datapack reload failed: " + throwable.getMessage())));
            return null;
        });
    }

    /**
     * §81 (2026-10-31, レビュー「書き込み途中の IOException でデータパックが中途半端に残る」): 以前は
     * N件目で失敗すると 1..N-1 は書かれたまま「失敗」と表示され、次の {@code /reload} で中途半端な状態が
     * ロードされていた。このメソッドはあくまで all-or-nothing になった:
     * <ol>
     *   <li>全件の書き込み先/削除先パスを先に解決し、{@link #requireInsidePack} でエディタパック内に
     *       あることを検証する（パストラバーサル対策の最終関門）</li>
     *   <li>触るファイルの現在の中身（存在しないなら {@code null}）を記録する</li>
     *   <li>途中で IOException が出たら記録を逆順に書き戻してから例外を再送出する</li>
     * </ol>
     * ノードJSONは小さいのでスナップショットをメモリに持っても問題ない。一時ディレクトリ＋{@code ATOMIC_MOVE} ではなく
     * この形にしたのは、非空ディレクトリの差し替えが多くのファイルシステムでアトミックにならないため。
     */
    private static void writeFiles(MinecraftServer server, SaveEditorDataPacket packet, Map<ResourceLocation, ResearchNode> parsed) throws IOException {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
        Path packRoot = worldRoot.resolve("datapacks").resolve(EDITOR_PACK_ID).normalize();
        Path nodeDir = packRoot.resolve("data").resolve("research_lib").resolve("research_node");

        Map<Path, String> writes = new LinkedHashMap<>();
        Path packMeta = requireInsidePack(packRoot, packRoot.resolve("pack.mcmeta"), null);
        if (!Files.exists(packMeta)) {
            writes.put(packMeta, "{\n  \"pack\": {\n    \"pack_format\": 15,\n"
                    + "    \"description\": \"ResearchLib in-game editor output (auto-generated, safe to hand-edit)\"\n  }\n}\n");
        }
        for (EditorSyncPacket.NodeEntry entry : packet.upserts()) {
            ResearchNode node = parsed.get(entry.id());
            JsonElement canonical = ResearchNode.CODEC.encodeStart(JsonOps.INSTANCE, node)
                    .result().orElseGet(() -> JsonParser.parseString(entry.json()));
            // §96: files are written in the published format (the same one a KubeJS script builds).
            JsonElement file = canonical.isJsonObject()
                    ? com.yuhhamu.researchlib.core.spec.NodeFormat.toFile(canonical.getAsJsonObject()) : canonical;
            writes.put(requireInsidePack(packRoot, nodeFile(nodeDir, entry.id()), entry.id()), GSON.toJson(file));
        }
        List<Path> deletions = new ArrayList<>();
        for (ResourceLocation deleted : packet.deletes()) {
            deletions.add(requireInsidePack(packRoot, nodeFile(nodeDir, deleted), deleted));
        }

        List<Snapshot> snapshots = new ArrayList<>();
        for (Path path : writes.keySet()) {
            snapshots.add(Snapshot.of(path));
        }
        for (Path path : deletions) {
            snapshots.add(Snapshot.of(path));
        }

        try {
            Files.createDirectories(nodeDir);
            for (Map.Entry<Path, String> write : writes.entrySet()) {
                Files.createDirectories(write.getKey().getParent());
                Files.writeString(write.getKey(), write.getValue(), StandardCharsets.UTF_8);
            }
            for (Path path : deletions) {
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            rollback(snapshots);
            throw e;
        }
    }

    /** §81: 書き込み/削除前のファイル状態。{@code content == null} は「元々存在しなかった」。 */
    private record Snapshot(Path path, byte[] content) {
        static Snapshot of(Path path) throws IOException {
            return new Snapshot(path, Files.exists(path) ? Files.readAllBytes(path) : null);
        }
    }

    /** §81: {@link #writeFiles} の巻き戻し。ここでの失敗はログに残すしかない（元の例外を潰すと原因が消える）。 */
    private static void rollback(List<Snapshot> snapshots) {
        for (int i = snapshots.size() - 1; i >= 0; i--) {
            Snapshot snapshot = snapshots.get(i);
            try {
                if (snapshot.content() == null) {
                    Files.deleteIfExists(snapshot.path());
                } else {
                    Files.write(snapshot.path(), snapshot.content());
                }
            } catch (IOException e) {
                LOGGER.error("research_lib: editor save rollback could not restore {}", snapshot.path(), e);
            }
        }
    }

    /**
     * §81 (レビュー3班が独立に指摘したパストラバーサル): {@link #nodeFile} は id の namespace/path を
     * そのままパスにつなぐため、{@code ..} を含む id はワールドの datapack ディレクトリ外への書き込み
     * ({@code Files.writeString} 、{@code Files.createDirectories} で中間ディレクトリも作られる) と削除
     * ({@code Files.deleteIfExists}) になりえた。正規化後のパスがエディタパック配下にないなら例外にして
     * 保存全体を中断する（必要権限が op level 2 なので、外部からの攻撃より「op が打ち違えてサーバー
     * ファイルを壊す」事故の方が現実的）。
     */
    private static Path requireInsidePack(Path packRoot, Path file, ResourceLocation id) throws IOException {
        Path normalized = file.normalize();
        if (!normalized.startsWith(packRoot)) {
            throw new IOException("refusing to touch " + normalized + (id == null ? "" : " for node id " + id)
                    + " - it is outside the editor datapack (" + packRoot + ")");
        }
        return normalized;
    }

    /**
     * §81: この id の research_node ファイルが配列形式（§13.7 の {@code conditions} バリアント群）か。
     * リロードリスナは選択後の1バリアントしか返さないので、その形のファイルをエディタ経由で書き戻すと
     * {@code conditions} が消える。読めない/存在しない場合は false（新規ノードはこちら）。エディタパックが
     * すでにその id を上書きしている場合は最優先パックの単一オブジェクト形式が返るので、その後の編集は通る。
     */
    /** True when some pack other than the editor's own datapack supplies this node's file. */
    private static boolean isBundledNode(MinecraftServer server, ResourceLocation id) {
        ResourceLocation resourcePath = new ResourceLocation(id.getNamespace(), "research_node/" + id.getPath() + ".json");
        for (Resource resource : server.getResourceManager().getResourceStack(resourcePath)) {
            if (!resource.sourcePackId().contains(EDITOR_PACK_ID)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isConditionalVariantFile(MinecraftServer server, ResourceLocation id) {
        ResourceLocation resourcePath = new ResourceLocation(id.getNamespace(), "research_node/" + id.getPath() + ".json");
        Optional<Resource> resource = server.getResourceManager().getResource(resourcePath);
        if (resource.isEmpty()) {
            return false;
        }
        try (InputStream in = resource.get().open();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return JsonParser.parseReader(reader).isJsonArray();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("research_lib: could not re-read {} to check for the §13.7 array form", resourcePath, e);
            return false;
        }
    }

    /** Only the {@code research_lib}-namespace path form matters for MVP (design doc: "新規作成
     * ノードはひとまずresearch_lib名前空間で書き込んでよい") - a non-{@code research_lib} id still
     * writes correctly (each namespace gets its own {@code data/<namespace>/research_node/}
     * subfolder within the same editor pack), it's simply not the assumed default.
     *
     * <p>§81: このメソッド自身は依然として id をそのままパスにつなぐ。安全性の保証は呼び出し側の
     * {@link #requireInsidePack}（と {@code ResearchNodeEditorValidator#unsafeIdReason}）が持つ。</p> */
    private static Path nodeFile(Path researchLibNodeDir, ResourceLocation id) {
        Path base = id.getNamespace().equals("research_lib")
                ? researchLibNodeDir
                : researchLibNodeDir.getParent().getParent().resolve(id.getNamespace()).resolve("research_node");
        return base.resolve(id.getPath() + ".json");
    }

    private static void fail(ServerPlayer player, String message) {
        NetworkHandler.sendEditorSaveResult(player, new EditorSaveResultPacket(false, truncate(message)));
    }

    /** §81: 検証エラー/警告を全部繋げると {@code EditorSaveResultPacket} の {@code writeUtf} 上限を越えうる。 */
    private static String truncate(String message) {
        return message.length() <= 4000 ? message : message.substring(0, 4000) + "... (truncated)";
    }
}
