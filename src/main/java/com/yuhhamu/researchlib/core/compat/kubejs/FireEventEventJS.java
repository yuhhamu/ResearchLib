package com.yuhhamu.researchlib.core.compat.kubejs;

import dev.latvian.mods.kubejs.typings.Info;
import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.event.ResearchNodeFireEventEffectEvent;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.util.JsonIO;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * §95 (2026-12-03, ユーザー指示「Kubejsにリスナーを追加するかたちにしてください」):
 * {@code research_lib:fire_event} の解禁効果を KubeJS の {@code server_scripts} から受け取るイベント。
 *
 * <pre>{@code
 * ResearchLibEvents.fireEvent('open_gate', event => {
 *   event.players.forEach(p => p.tell('The gate is open'))
 * })
 * }</pre>
 *
 * <p>名前は {@code data} の {@code "event"}(文字列)、または {@code data} そのものが文字列ならその値。
 * 名前を付けずに {@code ResearchLibEvents.fireEvent(event => ...)} と書くと、すべての fire_event を受け取る。</p>
 */
@Info("A research_lib:fire_event unlock effect ran. ResearchLibEvents.fireEvent('name', event => ...) gets one name; without a name, every event.")
public class FireEventEventJS extends EventJS {

    private final ResearchNodeFireEventEffectEvent event;
    @Nullable
    private final String name;

    public FireEventEventJS(ResearchNodeFireEventEffectEvent event, @Nullable String name) {
        this.event = event;
        this.name = name;
    }

    /**
     * The name a listener matches on: {@code data.event} when {@code data} is an object with a string
     * {@code event}, {@code data} itself when it is a string, otherwise {@code null}.
     */
    @Nullable
    public static String nameOf(JsonElement data) {
        if (data == null || data.isJsonNull()) {
            return null;
        }
        if (data.isJsonPrimitive() && data.getAsJsonPrimitive().isString()) {
            String s = data.getAsString().trim();
            return s.isEmpty() ? null : s;
        }
        if (data.isJsonObject() && data.getAsJsonObject().has("event")) {
            JsonElement e = data.getAsJsonObject().get("event");
            if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
                String s = e.getAsString().trim();
                return s.isEmpty() ? null : s;
            }
        }
        return null;
    }

    /** The event name (see {@link #nameOf}), or {@code null} when it has none. */
    @Nullable
    @Info("The event name, or null when it has none.")
    public String getName() {
        return name;
    }

    /** ID of the research node that was unlocked. */
    @Info("Id of the research node that was unlocked.")
    public String getNodeId() {
        return event.nodeId().toString();
    }

    /** The scope that unlocked it (team / server-wide / player UUID, design doc §6.5). */
    @Info("The scope that unlocked it: a team, the whole server or a player UUID.")
    public String getScopeKey() {
        return event.scopeKey().toString();
    }

    /** The {@code data} of the effect as a plain JS value (object, array, string, number), or {@code null}. */
    @Nullable
    @Info("The effect's data as a plain JS value, or null.")
    public Object getData() {
        JsonElement data = event.data();
        return data == null || data.isJsonNull() ? null : JsonIO.toObject(data);
    }

    @Info("The level the research was unlocked in.")
    public ServerLevel getLevel() {
        return event.level();
    }

    @Info("The server.")
    public MinecraftServer getServer() {
        return event.level().getServer();
    }

    /** Online players that share the unlocking scope (everyone online when progress is server-wide). */
    @Info("Online players in the unlocking scope (everyone online when progress is server-wide).")
    public List<ServerPlayer> getPlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer player : getServer().getPlayerList().getPlayers()) {
            if (event.scopeKey().equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                out.add(player);
            }
        }
        return out;
    }
}
