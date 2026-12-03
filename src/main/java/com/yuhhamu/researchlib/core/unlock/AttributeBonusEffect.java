package com.yuhhamu.researchlib.core.unlock;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in unlock effect {@code research_lib:attribute_bonus} (design doc §71 / F-7, 2026-09-10):
 * a permanent player {@link Attribute} bonus whose size is <b>proportional to the node's research
 * level</b> - the "採掘速度+10%/レベル" class of reward a levelled/infinite research exists to
 * express, and the gap that made F-7 worth doing (Factorio 2.0's infinite technologies grant exactly
 * this kind of permanent, per-level bonus - FFF-376's research/recipe productivity).
 *
 * <h3>JSON</h3>
 * <pre>{@code
 * {
 *   "type": "research_lib:attribute_bonus",
 *   "attribute": "minecraft:generic.movement_speed",
 *   "operation": "multiply_total",      // "addition" (default) | "multiply_base" | "multiply_total"
 *   "amount_per_level": 0.05            // final amount = amount_per_level x current level
 * }
 * }</pre>
 *
 * <h3>Why an attribute, and how the API was verified</h3>
 * <p>Attributes are the one vanilla mechanism for "a permanent, stacking, saved modifier on a
 * player" that other mods already cooperate with, and they need no mixin. Following §64's lesson
 * (a feature was skipped once on the assumption that no suitable API existed), the classes used here
 * were confirmed by ASM inspection of {@code forge-1.20.1-47.4.6_mapped_official_1.20.1-recomp.jar}
 * before any code was written: {@link AttributeInstance#addPermanentModifier},
 * {@code AttributeInstance#removeModifier(UUID)}, {@code AttributeModifier(UUID, String, double,
 * Operation)} and {@code BuiltInRegistries.ATTRIBUTE} all exist there.</p>
 *
 * <p><b>Idempotence.</b> The modifier's UUID is derived deterministically from
 * {@code (nodeId, attribute)}, so re-applying is a replace, never a stack: {@link #applyToPlayer}
 * removes any existing modifier with that UUID first and then adds the one for the current level.
 * That is what lets the bonus be recomputed freely on login, respawn, level-up, {@code /reload} and
 * revoke without ever double-counting - see {@link ResearchLevelEffects}.</p>
 *
 * <h3>Scope: who actually gets the bonus</h3>
 * <p>Research progress in ResearchLib belongs to a <em>scope</em> (§6.5: server-wide, an FTB team,
 * or a single player), not to a player. A player-carried bonus therefore applies to
 * <b>every online player whose resolved scope key is the one that owns the research</b> - a
 * server-wide scope means everyone, a team scope means that team, a per-player scope means that one
 * player. Offline members are not (and cannot be) touched here; they pick the bonus up from
 * {@link ResearchLevelEffects#resyncPlayer} on their next login, which is also what keeps a member
 * who joins a team later consistent.</p>
 *
 * <p><b>Unknown attribute id.</b> Attribute registries are frozen long before datapacks load, so an
 * id that names no registered attribute cannot be rejected at codec time without making
 * {@code research_node} loading depend on registry contents. It is instead reported once per id at
 * WARN with the offending node, and the effect is a no-op - deliberately loud rather than silent
 * (§52), but never fatal to the rest of the node.</p>
 */
public record AttributeBonusEffect(ResourceLocation attribute, AttributeModifier.Operation operation, double amountPerLevel)
        implements ResearchUnlockEffect, PlayerLevelEffect {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Ids already reported as unknown, so a misconfigured node warns once instead of every tick a
     * player logs in. */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private static final Codec<AttributeModifier.Operation> OPERATION_CODEC = Codec.STRING.comapFlatMap(
            s -> switch (s.toLowerCase(Locale.ROOT)) {
                case "addition" -> DataResult.success(AttributeModifier.Operation.ADDITION);
                case "multiply_base" -> DataResult.success(AttributeModifier.Operation.MULTIPLY_BASE);
                case "multiply_total" -> DataResult.success(AttributeModifier.Operation.MULTIPLY_TOTAL);
                // §52: an unrecognised operation is an error, not a silent fall back to ADDITION -
                // "+0.1" and "+10%" are wildly different rewards to hand a player by accident.
                default -> DataResult.error(() -> "Unknown attribute modifier operation: '" + s
                        + "' (expected addition / multiply_base / multiply_total)");
            },
            op -> op.name().toLowerCase(Locale.ROOT));

    public static final Codec<AttributeBonusEffect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("attribute").forGetter(AttributeBonusEffect::attribute),
            OPERATION_CODEC.optionalFieldOf("operation", AttributeModifier.Operation.ADDITION).forGetter(AttributeBonusEffect::operation),
            Codec.DOUBLE.fieldOf("amount_per_level").forGetter(AttributeBonusEffect::amountPerLevel)
    ).apply(instance, AttributeBonusEffect::new));

    public static final UnlockEffectType<AttributeBonusEffect> TYPE =
            ResearchUnlockEffects.register(new ResourceLocation(ResearchLib.MODID, "attribute_bonus"), CODEC);

    @Override
    public void apply(ServerLevel level, UUID scopeKey, ResourceLocation nodeId) {
        applyAtLevel(level, scopeKey, nodeId, 1);
    }

    /** Pushes the level-{@code nodeLevel} bonus to every online player in {@code scopeKey}. */
    @Override
    public void applyAtLevel(ServerLevel level, UUID scopeKey, ResourceLocation nodeId, int nodeLevel) {
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (scopeKey.equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                applyToPlayer(player, nodeId, nodeLevel);
            }
        }
    }

    @Override
    public void applyToPlayer(ServerPlayer player, ResourceLocation nodeId, int level) {
        Attribute resolved = BuiltInRegistries.ATTRIBUTE.get(attribute);
        if (resolved == null) {
            if (WARNED.add(attribute.toString())) {
                LOGGER.warn("research_lib: node {} declares an attribute_bonus on unknown attribute {} - the effect will do nothing",
                        nodeId, attribute);
            }
            return;
        }
        AttributeInstance instance = player.getAttribute(resolved);
        if (instance == null) {
            return; // this entity simply does not have that attribute; nothing to modify
        }
        UUID modifierId = modifierId(nodeId, attribute);
        // Always remove first: this method is the single point where the bonus is (re)established,
        // so it must converge from any prior state - including a stale modifier saved into the
        // player's NBT by addPermanentModifier on an earlier session.
        instance.removeModifier(modifierId);
        if (level <= 0 || amountPerLevel == 0) {
            return;
        }
        instance.addPermanentModifier(new AttributeModifier(modifierId,
                "research_lib:" + nodeId + "/" + attribute, amountPerLevel * level, operation));
    }

    /** Deterministic per-(node, attribute) modifier UUID - see the class Javadoc on idempotence. */
    public static UUID modifierId(ResourceLocation nodeId, ResourceLocation attribute) {
        return UUID.nameUUIDFromBytes(("research_lib:attribute_bonus:" + nodeId + ":" + attribute)
                .getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public UnlockEffectType<?> type() {
        return TYPE;
    }
}
