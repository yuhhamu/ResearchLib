package com.yuhhamu.researchlib.core.progress;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Mutable per-scope research progress (design doc §6.9): currency progress, unlocked node set and
 * the research queue.
 *
 * <p><b>2026-08-14再改訂</b>: 通貨進捗は当初スコープ共有の単一{@code currencyPool}（{@code Map<currency,
 * amount>}）として保持していたが、これはFactorio本家の実際の挙動（技術ごとに投入済み科学パックの消費
 * 進捗を個別保存し、他の技術には一切流用しない、design doc §6.3引用参照）と食い違うことが判明したため、
 * ノードIDをキーとする{@link #nodeProgress}へ構造を改めた。あるノードに投入された通貨は、そのノード
 * 専用の進捗としてのみ記録され、同じ通貨を要求する別のノードには一切流用されない。
 *
 * <p><b>§60 (2026-09-08, ユーザー要望「研究中の物はキューの先頭にしてください」)</b>: 「現在選択中の
 * ノード」を保持していた独立フィールド {@code selectedNode} を<b>廃止</b>し、
 * <b>{@link #queue}の先頭 = 現在研究中のノード</b>という単一のモデルへ一本化した（{@link #activeNode()}）。
 * 「選択中」と「キュー」という2つの状態を別々に持つ限り、両者の食い違い（キューに入っていない選択中
 * ノード、先頭がキューの2番目より後ろに描かれる等）を各呼び出し側が個別に吸収し続ける必要があり、
 * ドラッグ並べ替えで先頭が入れ替わる今回の仕様とは特に相性が悪いと判断した。旧NBTの移行は
 * {@link #load(CompoundTag)} を参照。
 */
public final class ScopeProgress {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** nodeId -> (currencyId -> そのノードに投入済みの蓄積量)。§6.3・§6.9参照。 */
    private final Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress = new HashMap<>();
    /** nodeId -> 投入済みの<b>共有ワーク量</b>({@link ResearchWork}単位。§74, 2026-09-28)。
     * {@code science_pack_cost}を持つノード専用で、{@link #nodeProgress}の通貨蓄積とは別物。
     *
     * <p>§42〜§73では「完了済みサイクル数(整数)」だけをここで共有し、サイクル内の端数は各研究所・
     * 研究台のローカル変数({@code scienceCycleTicks} / {@code progressAccumulator})が持っていた。
     * §74でその端数ごとこのマップへ移し、<b>1ノードにつき1本の共有ワーク量</b>を唯一の真実とした -
     * 並列研究時に各機械が別々のサイクルタイマーを回している状態を解消し、ノード切替やレベルアップの
     * たびに機械1台あたり最大1サイクルぶんの作業が捨てられていた問題(§53/§71のガード)も同時に消す。
     * 完了サイクル数は {@code ResearchWork.cycles(work, processing_ticks)} の導出値になった。 */
    private final Map<ResourceLocation, Long> scienceWork = new HashMap<>();
    // §75 (2026-09-28, 実機FAIL「全研究所に生産性モジュールの表示が出ている」): §74.1 put the
    // productivity bank here, i.e. shared per node across the whole scope - so a single lab with a
    // productivity module lit the purple bar on every lab in the world. Productivity is a property
    // of ONE machine, so its bank moved into the block entity (ResearchLabBlockEntity
    // .productivityWork) where it belongs. What stays shared is only the research itself.
    /** nodeId -> 完了済みレベル数(§71 F-7, 2026-09-10追加): {@code levels}を持つノード専用。
     * 「いま研究中のレベル」= この値 + 1。1レベル完了ごとに+1され、{@link #scienceWork}側は
     * 0へ戻る(レベル内のサイクル進捗はレベルをまたいで持ち越さない - 次のレベルは要求サイクル数
     * そのものが変わるため)。{@code levels}を持たない従来ノードにはエントリが作られないので、
     * 既存セーブとの互換は「キーが無い=0レベル完了」で自然に成立する。 */
    private final Map<ResourceLocation, Integer> nodeLevels = new HashMap<>();
    private final Set<ResourceLocation> unlockedNodes = new HashSet<>();
    /** §60: 研究キュー。<b>先頭要素が現在研究中のノード</b>（{@link #activeNode()}）。空 = 研究待機中。
     *
     * <p><b>§72 (2026-09-10)</b>: このリストは<b>多重集合</b>である - 同一ノードIDが複数回現れてよく、
     * <b>1エントリ = 1レベル</b>を表す(Factorio本家がレベル研究を「同じ技術をもう一度キューへ入れると
     * 次のレベルとして積まれる」形で扱うのに合わせた)。あるエントリが表すレベルは
     * {@link #queueLevelAt(int)} のとおり位置から決まる。レベルを持たない通常ノードは
     * {@link #queueOccurrenceLimit} が 1 を返すので、従来どおり重複できない。 */
    private final List<ResourceLocation> queue = new ArrayList<>();
    /** §72: 「完了したら最後尾へ自動再投入する」無限ノードの集合(キューカードの🔁トグル)。
     * スコープ単位の設定であり進捗そのものではないので、{@link #clearNodeProgress}(= 再ロック/grant/
     * revoke)では消さない - プレイヤーが明示的にトグルを切るか {@link #resetAll} だけが消す。
     * 無限ノード以外は決してここへ入らない({@code ToggleRepeatPacket} がサーバー側で検証し、
     * ロード時にも再検証する)。 */
    private final Set<ResourceLocation> repeatNodes = new HashSet<>();

    /**
     * §81 (2026-10-31): 「孤児」エントリ - ロード時に存在しなかったノードIDを指すNBTエントリを
     * <b>そのまま持ち越し</b>、{@link #save()} で再度書き出すための退避場所。
     *
     * <p>§6.11の既存挙動は「存在しないノードの進捗は捨てる」だったが、これはデータパックが
     * <b>永久に</b>そのノードを捨てた場合と、JSONの構文ミスで<b>一時的に</b>ロードに失敗した場合を
     * 区別できない。後者ではサーバーを一度起動しただけで進行中のワークとキューが次のセーブで
     * 消え、JSONを直しても戻らない - {@code unlocked_nodes} だけが意図的に保持されていた理由と
     * まったく同じ論理が、進捗側にも当てはまる。孤児は読み書きのどちらでも解釈されないので、
     * ノードが戻ってくれば次のロードでそのまま生きたエントリになる。明示的な破棄は
     * {@link #clearOrphans()}だけ。</p>
     *
     * <p>キーは生のNBT文字列のまま。{@link LinkedHashMap}なのはセーブの差分を安定させるため。</p>
     */
    private final Map<String, Long> orphanScienceWork = new LinkedHashMap<>();
    /** §81: 孤児の {@code node_levels} エントリ。{@link #orphanScienceWork} 参照。 */
    private final Map<String, Integer> orphanNodeLevels = new LinkedHashMap<>();
    /** §81: 孤児の {@code node_progress} エントリ(通貨進捗)。{@link #orphanScienceWork} 参照。 */
    private final Map<String, CompoundTag> orphanNodeProgress = new LinkedHashMap<>();
    /** §81: 孤児のキューエントリ。位置は復元できないので、保存時に生きている
     * キューの<b>末尾</b>へ連結する - ノードが戻るとキューの最後尾に再登場する。 */
    private final List<String> orphanQueue = new ArrayList<>();

    /** §72: 1つのノードがキューに同時に存在できる上限。無限ノードは理論上いくらでも積めてしまうため、
     * {@code ReorderQueuePacket} のdecode上限512とも整合する常識的な天井を置く。 */
    public static final int MAX_QUEUE_OCCURRENCES = 64;
    /** §72: キュー全体の長さの上限({@code ReorderQueuePacket} のdecode上限と同じ値)。 */
    public static final int MAX_QUEUE_SIZE = 512;

    /**
     * §72: {@code node} をキューへ最大何エントリまで置けるか。
     *
     * <ul>
     *   <li>レベルを持たない通常ノード … 1(従来どおり重複不可)</li>
     *   <li>有限レベルノード … {@code max_level - 完了済みレベル数}(完了分は積めない)</li>
     *   <li>無限ノード … {@link #MAX_QUEUE_OCCURRENCES}</li>
     * </ul>
     */
    public static int queueOccurrenceLimit(ResearchNode node, int completedLevels) {
        if (node == null) {
            return 0;
        }
        if (node.levels().isEmpty()) {
            return 1;
        }
        var levels = node.levels().get();
        if (levels.infinite()) {
            return MAX_QUEUE_OCCURRENCES;
        }
        return Math.max(0, Math.min(MAX_QUEUE_OCCURRENCES, levels.maxLevel() - completedLevels));
    }

    /** §72: キュー内に {@code nodeId} が何エントリあるか。 */
    public int countInQueue(ResourceLocation nodeId) {
        int count = 0;
        for (ResourceLocation id : queue) {
            if (id.equals(nodeId)) {
                count++;
            }
        }
        return count;
    }

    /**
     * §72: キューの {@code index} 番目のエントリが表す<b>レベル</b> =
     * 「完了済みレベル数 + そのエントリより前にある同一ノードの出現数 + 1」。先頭エントリのレベルは
     * 常に {@code getCompletedLevels + 1}(= {@code ResearchProgressStore#activeLevel})になるので、
     * 研究所・研究台・ETA が見ている「今のレベル」とこの式は構造的に一致する。
     */
    public int queueLevelAt(int index) {
        if (index < 0 || index >= queue.size()) {
            return 1;
        }
        ResourceLocation id = queue.get(index);
        int before = 0;
        for (int i = 0; i < index; i++) {
            if (queue.get(i).equals(id)) {
                before++;
            }
        }
        return getCompletedLevels(id) + before + 1;
    }

    /** §72: read-only view of the "auto re-queue on completion" node set (used by the S2C sync packet). */
    public Set<ResourceLocation> repeatNodes() {
        return repeatNodes;
    }

    /** §72: is {@code nodeId} marked to be appended back to the queue's tail when a level finishes? */
    public boolean isRepeat(ResourceLocation nodeId) {
        return repeatNodes.contains(nodeId);
    }

    /** §72: sets/clears the repeat flag; returns the value actually stored. */
    public boolean setRepeat(ResourceLocation nodeId, boolean repeat) {
        if (repeat) {
            repeatNodes.add(nodeId);
        } else {
            repeatNodes.remove(nodeId);
        }
        return repeat;
    }

    public Set<ResourceLocation> unlockedNodes() {
        return unlockedNodes;
    }

    /**
     * §60: the node currently being researched - by definition the queue's head, or empty when the
     * queue is empty (the "no selection, lab idles" state of §6.3/§6.4). This replaced the old
     * {@code selectedNode()} accessor; every server-side consumer (lab, bench, command, KubeJS
     * binding, {@link ResearchProgressStore}) reads research target through here now, so there is
     * exactly one place where "what is being researched" is defined.
     */
    public Optional<ResourceLocation> activeNode() {
        return queue.isEmpty() ? Optional.empty() : Optional.of(queue.get(0));
    }

    /** The live research queue, front-to-back; index 0 is the node currently being researched (§60). */
    public List<ResourceLocation> queue() {
        return queue;
    }

    /** Read-only view of the full node-progress map (used by the S2C sync packet, §6.9). */
    public Map<ResourceLocation, Map<ResourceLocation, Long>> nodeProgress() {
        return nodeProgress;
    }

    /**
     * Adds {@code amount} of {@code currency} to {@code nodeId}'s own progress, clamping on
     * overflow (§7.4 safety clamp #3). This is the only place currency progress is recorded -
     * it is never shared with, or drawn from, any other node's progress.
     */
    public void addNodeCurrency(ResourceLocation nodeId, ResourceLocation currency, long amount) {
        Map<ResourceLocation, Long> perCurrency = nodeProgress.computeIfAbsent(nodeId, k -> new HashMap<>());
        perCurrency.merge(currency, amount, (existing, added) -> {
            long sum = existing + added;
            return sum < existing ? Long.MAX_VALUE : sum;
        });
    }

    /** {@code nodeId}'s own accumulated progress for {@code currency} (0 if never contributed to). */
    public long getNodeCurrency(ResourceLocation nodeId, ResourceLocation currency) {
        Map<ResourceLocation, Long> perCurrency = nodeProgress.get(nodeId);
        return perCurrency == null ? 0L : perCurrency.getOrDefault(currency, 0L);
    }

    /**
     * Discards {@code nodeId}'s progress entry entirely (called once a non-levelled node unlocks -
     * §6.3, no longer needed - and by {@code adminGrant}/{@code adminRevoke}/{@code adminReset}).
     *
     * <p>§71: this also drops the node's <b>completed level count</b>, which is what makes the
     * creative "再ロック" button (§63) and {@code /research revoke} put a levelled node genuinely back
     * to square one instead of leaving it at level 7 with nothing unlocked. The level-up path
     * deliberately does <em>not</em> come through here - it uses {@link #clearCycleProgress}.</p>
     */
    public void clearNodeProgress(ResourceLocation nodeId) {
        nodeProgress.remove(nodeId);
        scienceWork.remove(nodeId);
        nodeLevels.remove(nodeId);
    }

    /**
     * §71: resets only the <b>within-level</b> cycle counter, keeping the completed-level count.
     * Used when a level of a levelled node completes and another level follows: the next level's
     * {@code times} is a different number, so carrying the old cycle count into it would be
     * meaningless (and, for a shrinking-denominator edge case, would complete the next level
     * instantly).
     */
    public void clearCycleProgress(ResourceLocation nodeId) {
        scienceWork.remove(nodeId);
    }

    /** §71: read-only view of nodeId -> completed level count (used by the S2C sync packet). */
    public Map<ResourceLocation, Integer> nodeLevelsView() {
        return nodeLevels;
    }

    /** §71: how many levels of {@code nodeId} are already finished (0 for an untouched or non-levelled node). */
    public int getCompletedLevels(ResourceLocation nodeId) {
        return nodeLevels.getOrDefault(nodeId, 0);
    }

    /** §71: records one finished level of {@code nodeId}, returning the new completed-level count. */
    public int addCompletedLevel(ResourceLocation nodeId) {
        return nodeLevels.merge(nodeId, 1, Integer::sum);
    }

    /** §71: force-sets the completed-level count (admin grant on a levelled node, and the load-time
     * clamp when a datapack lowered {@code max_level} under a save that had gone past it). */
    public void setCompletedLevels(ResourceLocation nodeId, int levels) {
        if (levels <= 0) {
            nodeLevels.remove(nodeId);
        } else {
            nodeLevels.put(nodeId, levels);
        }
    }

    /** §74: read-only view of the full node -> shared work map (used by the S2C sync packet). */
    public Map<ResourceLocation, Long> scienceWorkView() {
        return scienceWork;
    }

    /** §74: {@code nodeId}'s shared work total ({@link ResearchWork} units, 0 if never contributed to). */
    public long getScienceWork(ResourceLocation nodeId) {
        return scienceWork.getOrDefault(nodeId, 0L);
    }

    /**
     * §74: pumps {@code amount} work into {@code nodeId}'s shared pool - the one mutation every
     * research lab and research bench performs, once per tick, for whatever the scope is currently
     * researching. Never goes negative, and never silently overflows (the callers already clamp to
     * the node's remaining work, this is only the arithmetic backstop).
     */
    public long addScienceWork(ResourceLocation nodeId, long amount) {
        if (amount <= 0) {
            return getScienceWork(nodeId);
        }
        return scienceWork.merge(nodeId, amount, (a, b) -> {
            long sum = a + b;
            return sum < 0 ? Long.MAX_VALUE : sum;
        });
    }

    /** §74: force-sets the shared work (admin grant/revoke paths and the load-time migration). */
    public void setScienceWork(ResourceLocation nodeId, long work) {
        if (work <= 0) {
            scienceWork.remove(nodeId);
        } else {
            scienceWork.put(nodeId, work);
        }
    }

    /**
     * §15.2 admin {@code /research reset}: wipes every field back to a fresh scope's state
     * (unlocked nodes, per-node currency progress, queue - which per §60 also clears whatever was
     * being researched). Does not itself mark the backing {@link ResearchProgressSavedData} dirty
     * or trigger a client resync - the caller ({@link ResearchProgressStore#adminReset}) is
     * responsible for that.
     */
    public void resetAll() {
        nodeProgress.clear();
        scienceWork.clear();
        nodeLevels.clear();
        repeatNodes.clear();
        unlockedNodes.clear();
        queue.clear();
        clearOrphans(); // §81: /research reset は「このスコープを白紙に」なので孤児も消す
    }

    /**
     * §81: 孤児エントリ({@link #orphanScienceWork} 参照)を破棄する唯一の経路。ノードを
     * 本当に廃止したときに管理者が明示的に呼ぶためのもので、ロード・保存は決して呼ばない。
     *
     * @return 破棄したエントリ数
     */
    public int clearOrphans() {
        int count = orphanCount();
        orphanScienceWork.clear();
        orphanNodeLevels.clear();
        orphanNodeProgress.clear();
        orphanQueue.clear();
        return count;
    }

    /** §81: 現在持ち越している孤児エントリの総数(管理コマンドの表示用)。 */
    public int orphanCount() {
        return orphanScienceWork.size() + orphanNodeLevels.size() + orphanNodeProgress.size() + orphanQueue.size();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();

        CompoundTag progressTag = new CompoundTag();
        nodeProgress.forEach((nodeId, perCurrency) -> {
            CompoundTag perCurrencyTag = new CompoundTag();
            perCurrency.forEach((currency, amount) -> perCurrencyTag.putLong(currency.toString(), amount));
            progressTag.put(nodeId.toString(), perCurrencyTag);
        });
        // §81: 孤児を同じタグへ書き戻す。生きているエントリとキーが衝突することはない -
        // ロード時に「ノードが存在する/しない」のどちらか一方にしか入らない。
        orphanNodeProgress.forEach(progressTag::put);
        tag.put("node_progress", progressTag);

        // §74: the shared work pool replaces the pre-§74 `science_cycles` integer map. The old key
        // is no longer written; load() still reads it and converts (see there), so a world saved
        // before §74 keeps its research progress and a world saved after it simply has no
        // `science_cycles` tag left to convert on the next load.
        CompoundTag scienceWorkTag = new CompoundTag();
        scienceWork.forEach((nodeId, work) -> scienceWorkTag.putLong(nodeId.toString(), work));
        orphanScienceWork.forEach(scienceWorkTag::putLong); // §81
        tag.put("science_work", scienceWorkTag);


        // §71: completed level count per levelled node. Absent key = 0 completed levels, so a save
        // written before §71 loads as "nothing levelled yet" without any migration step.
        CompoundTag nodeLevelsTag = new CompoundTag();
        nodeLevels.forEach((nodeId, level) -> nodeLevelsTag.putInt(nodeId.toString(), level));
        orphanNodeLevels.forEach(nodeLevelsTag::putInt); // §81
        tag.put("node_levels", nodeLevelsTag);

        ListTag unlocked = new ListTag();
        unlockedNodes.forEach(id -> unlocked.add(StringTag.valueOf(id.toString())));
        tag.put("unlocked_nodes", unlocked);

        // §60: no more "selected_node" key - the queue's head is the selection. Old worlds that
        // still carry one are migrated on load (see load()); nothing writes it again.
        ListTag queueTag = new ListTag();
        queue.forEach(id -> queueTag.add(StringTag.valueOf(id.toString())));
        // §81: 孤児キューエントリは末尾へ - 元の位置は復元できないが、捨てるよりは良い。
        orphanQueue.forEach(id -> queueTag.add(StringTag.valueOf(id)));
        tag.put("queue", queueTag);

        // §72: the "repeat this infinite research forever" toggle set. Absent key = nothing repeats,
        // so a pre-§72 save simply loads with every toggle off.
        ListTag repeatTag = new ListTag();
        repeatNodes.forEach(id -> repeatTag.add(StringTag.valueOf(id.toString())));
        tag.put("repeat_nodes", repeatTag);

        return tag;
    }

    /**
     * Loads progress from NBT. §6.11 data-integrity handling: any {@code node_progress} /
     * {@code science_cycles} entry keyed by a node ID that no longer exists in the currently loaded
     * registry (e.g. a datapack update removed/renamed it between server runs) is discarded and
     * INFO-logged - this is an expected, unremarkable consequence of a datapack change, not a
     * warning-worthy anomaly. {@code unlocked_nodes} entries are intentionally NOT filtered: an
     * unlocked node staying "unlocked" even if later removed from the datapack is harmless and
     * desirable (already-granted progress/rewards should not be revoked).
     *
     * <p><b>§81 (2026-10-31) - "discarded" now means "parked", not "deleted".</b> The paragraph
     * above assumed a missing node id always means a datapack deliberately removed it. It equally
     * means a datapack <em>temporarily</em> failed to load that node (one JSON syntax error is
     * enough), and in that case the old code deleted the scope's in-flight work, queue entries and
     * level counts on the next save - unrecoverably, even after the JSON was fixed. Those entries
     * are now kept verbatim in {@code orphan*} and re-written by {@link #save()}, so a reload brings
     * them straight back; only {@link #clearOrphans()} throws them away. See
     * {@link #orphanScienceWork}.</p>
     *
     * <p><b>§60 queue handling change.</b> Queue entries referencing nodes that no longer exist used
     * to be left in place and skipped later, when the queue was popped (§6.11). That is no longer
     * safe: under the unified model the queue's <i>head</i> is the node being researched, so a
     * dangling head would stall the lab indefinitely instead of being skipped at some future pop.
     * They are therefore dropped here, at load, which keeps §6.11's actual intent ("a deleted node
     * in the queue is silently passed over, never selected") while making it hold for the head too.
     * Logged at debug level only, in line with §6.11 calling this the unremarkable case.</p>
     *
     * <p><b>§60 old-save migration.</b> A world written before the unification still has a
     * {@code selected_node} string alongside {@code queue}. It is read here and re-inserted as the
     * queue's head (removing any duplicate occurrence further back), so a player who was mid-research
     * keeps researching exactly the same node across the update; per-node progress
     * ({@code node_progress}/{@code science_cycles}) is keyed by node ID and untouched by this, so no
     * accumulated research is lost. A {@code selected_node} referencing a node that no longer exists
     * is dropped with the same INFO log the pre-§60 code emitted for that case.</p>
     */
    public static ScopeProgress load(CompoundTag tag) {
        ScopeProgress progress = new ScopeProgress();

        CompoundTag progressTag = tag.getCompound("node_progress");
        for (String nodeKey : progressTag.getAllKeys()) {
            ResourceLocation nodeId = ResourceLocation.tryParse(nodeKey);
            if (nodeId == null) {
                continue;
            }
            if (!ResearchDataManager.nodes().containsKey(nodeId)) {
                // §81: 捨てるのではなく孤児として持ち越す({@link #orphanScienceWork} 参照)。
                progress.orphanNodeProgress.put(nodeKey, progressTag.getCompound(nodeKey).copy());
                LOGGER.info("research_lib: node {} is not in the loaded data - keeping its stored currency progress as an orphan (§81)", nodeId);
                continue;
            }
            CompoundTag perCurrencyTag = progressTag.getCompound(nodeKey);
            Map<ResourceLocation, Long> perCurrency = new HashMap<>();
            for (String currencyKey : perCurrencyTag.getAllKeys()) {
                ResourceLocation currencyId = ResourceLocation.tryParse(currencyKey);
                if (currencyId != null) {
                    perCurrency.put(currencyId, perCurrencyTag.getLong(currencyKey));
                }
            }
            progress.nodeProgress.put(nodeId, perCurrency);
        }

        CompoundTag scienceWorkTag = tag.getCompound("science_work");
        for (String nodeKey : scienceWorkTag.getAllKeys()) {
            ResourceLocation nodeId = ResourceLocation.tryParse(nodeKey);
            if (nodeId == null) {
                continue;
            }
            if (!ResearchDataManager.nodes().containsKey(nodeId)) {
                // §81: 旧挙動はここで捨てていたが、ノードJSONの一時的な構文ミスでも同じ経路を
                // 通るため、進行中のワークが次の保存で永久に消えていた。孤児として持ち越す。
                progress.orphanScienceWork.put(nodeKey, scienceWorkTag.getLong(nodeKey));
                continue;
            }
            progress.scienceWork.put(nodeId, scienceWorkTag.getLong(nodeKey));
        }


        // §71: same §6.11 policy as node_progress/science_work - an entry keyed by a node that no
        // longer exists is discarded. Additionally the stored count is clamped to the node's current
        // max_level, so lowering `max_level` (or dropping `levels` entirely) in a datapack update
        // leaves a legal state instead of a node stuck above its own ceiling.
        CompoundTag nodeLevelsTag = tag.getCompound("node_levels");
        for (String nodeKey : nodeLevelsTag.getAllKeys()) {
            ResourceLocation nodeId = ResourceLocation.tryParse(nodeKey);
            if (nodeId == null) {
                continue;
            }
            var node = ResearchDataManager.nodes().get(nodeId);
            if (node == null) {
                progress.orphanNodeLevels.put(nodeKey, nodeLevelsTag.getInt(nodeKey)); // §81
                continue;
            }
            int stored = nodeLevelsTag.getInt(nodeKey);
            if (stored <= 0) {
                continue;
            }
            int cap = node.levels().map(l -> l.infinite() ? Integer.MAX_VALUE : l.maxLevel()).orElse(1);
            if (stored > cap) {
                LOGGER.info("research_lib: clamping stored level {} of node {} to its current maximum {}", stored, nodeId, cap);
                stored = cap;
            }
            progress.nodeLevels.put(nodeId, stored);
        }

        // §74: migration of a world saved before the shared work pool existed. The old key held
        // COMPLETED CYCLES, so one entry is worth `cycles × processing_ticks` work at the level that
        // save was on - which is why this runs after node_levels above rather than beside the
        // science_work read: the cycle length of a levelled node depends on the level it is on.
        // The sub-cycle remainder that used to live inside each machine is simply not recoverable
        // (it was never in the save), so a migrated world loses at most one cycle per machine, once.
        CompoundTag legacyCyclesTag = tag.getCompound("science_cycles");
        for (String nodeKey : legacyCyclesTag.getAllKeys()) {
            ResourceLocation nodeId = ResourceLocation.tryParse(nodeKey);
            if (nodeId == null) {
                continue;
            }
            var node = ResearchDataManager.nodes().get(nodeId);
            if (node == null) {
                continue; // §6.11
            }
            int cycles = legacyCyclesTag.getInt(nodeKey);
            if (cycles <= 0 || progress.scienceWork.containsKey(nodeId)) {
                continue; // already migrated (both keys present = a save written mid-upgrade)
            }
            int level = progress.getCompletedLevels(nodeId) + 1;
            long migrated = (long) cycles * ResearchWork.unitWork(node.effectiveProcessingTicks(level));
            progress.scienceWork.put(nodeId, migrated);
            LOGGER.info("research_lib: migrated {} completed cycles of node {} to {} shared work units (§74)",
                    cycles, nodeId, migrated);
        }

        ListTag unlocked = tag.getList("unlocked_nodes", Tag.TAG_STRING);
        for (int i = 0; i < unlocked.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(unlocked.getString(i));
            if (id != null) {
                progress.unlockedNodes.add(id);
            }
        }

        // §72: the queue is a MULTISET now - duplicates of the same node are legal and each entry
        // stands for one level. What is enforced here instead of "no duplicates" is the same cap the
        // enqueue path applies (queueOccurrenceLimit), so a datapack update that lowered max_level or
        // dropped `levels` from a node cannot leave a save holding more entries of it than are legal;
        // the overflow is dropped exactly like a dangling id. Pre-§72 saves contain no duplicates at
        // all, so they load byte-identically to before.
        ListTag queueTag = tag.getList("queue", Tag.TAG_STRING);
        for (int i = 0; i < queueTag.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(queueTag.getString(i));
            if (id == null) {
                continue;
            }
            ResearchNode queuedNode = ResearchDataManager.nodes().get(id);
            if (queuedNode == null) {
                // §81: キューからは外す(先頭に居坐って研究を止めてしまうので §60 の判断はそのまま)が、
                // ID自体は孤児として残すので、ノードが戻れば末尾に再登場する。
                progress.orphanQueue.add(queueTag.getString(i));
                LOGGER.debug("research_lib: queued node {} is not in the loaded data - kept as an orphan queue entry (§81)", id);
                continue;
            }
            if (progress.queue.size() >= MAX_QUEUE_SIZE) {
                LOGGER.info("research_lib: truncating a stored research queue longer than {} entries", MAX_QUEUE_SIZE);
                break;
            }
            int limit = queueOccurrenceLimit(queuedNode, progress.getCompletedLevels(id));
            if (progress.countInQueue(id) >= limit) {
                LOGGER.debug("research_lib: dropping surplus queue entry for node {} (limit {})", id, limit);
                continue;
            }
            progress.queue.add(id);
        }

        // §72: repeat flags. Re-validated against the current data - a node that lost its `levels`
        // (or is no longer infinite) silently loses the flag rather than keeping a setting whose UI
        // no longer exists.
        ListTag repeatTag = tag.getList("repeat_nodes", Tag.TAG_STRING);
        for (int i = 0; i < repeatTag.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(repeatTag.getString(i));
            if (id == null) {
                continue;
            }
            ResearchNode repeatNode = ResearchDataManager.nodes().get(id);
            if (repeatNode == null || repeatNode.levels().map(l -> !l.infinite()).orElse(true)) {
                LOGGER.debug("research_lib: dropping repeat flag for node {} which is no longer an infinite research", id);
                continue;
            }
            progress.repeatNodes.add(id);
        }

        // §60 migration: pre-unification saves carry the research target in its own key.
        if (tag.contains("selected_node")) {
            ResourceLocation selected = ResourceLocation.tryParse(tag.getString("selected_node"));
            if (selected == null || !ResearchDataManager.nodes().containsKey(selected)) {
                LOGGER.info("research_lib: previously selected node {} no longer exists in the loaded data; clearing selection",
                        tag.getString("selected_node"));
            } else if (!selected.equals(progress.queue.isEmpty() ? null : progress.queue.get(0))) {
                progress.queue.remove(selected);
                progress.queue.add(0, selected);
                LOGGER.info("research_lib: migrated previously selected node {} to the head of the research queue (§60)", selected);
            }
        }
        return progress;
    }
}
