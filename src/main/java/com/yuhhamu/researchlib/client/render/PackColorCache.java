package com.yuhhamu.researchlib.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.model.data.ModelData;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Optional;
import java.util.Map;

/**
 * The "image colour" of a science pack, used to tint the lab's ring holders (decision
 * 2026-09-10: the ring shows the packs actually inserted, in their own colours). Derived on the
 * client from the average of the opaque pixels of the item's particle sprite, so it needs no
 * data-pack field and works for any other mod's pack item unchanged. Cached per item; the cache is
 * dropped on resource reload because sprites (and therefore colours) may change.
 */
public final class PackColorCache {

    private static final int FALLBACK = 0x9aa3ad; // neutral grey when a sprite cannot be sampled
    private static final Map<Item, Integer> CACHE = new HashMap<>();

    private PackColorCache() {
    }

    public static void clear() {
        CACHE.clear();
    }

    /** Packed 0xRRGGBB colour for the item. */
    public static int colorOf(Item item) {
        Integer cached = CACHE.get(item);
        if (cached != null) {
            return cached;
        }
        int color = sample(item);
        CACHE.put(item, color);
        return color;
    }

    private static int sample(Item item) {
        try {
            Minecraft mc = Minecraft.getInstance();
            BakedModel model = mc.getItemRenderer().getModel(new ItemStack(item), null, null, 0);
            TextureAtlasSprite sprite = model.getParticleIcon(ModelData.EMPTY);
            if (sprite == null) {
                return FALLBACK;
            }
            ResourceLocation spriteName = sprite.contents().name();
            if (spriteName.equals(MissingTextureAtlasSprite.getLocation())) {
                return FALLBACK;
            }
            // Read the sprite's source PNG straight from the resource manager rather than poking at
            // the atlas: the source image is exactly what the artist drew, and NativeImage.read is a
            // stable API across 1.20.x.
            ResourceLocation file = new ResourceLocation(spriteName.getNamespace(), "textures/" + spriteName.getPath() + ".png");
            Optional<Resource> resource = mc.getResourceManager().getResource(file);
            if (resource.isEmpty()) {
                return FALLBACK;
            }
            long r = 0, g = 0, b = 0, n = 0;
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                int width = image.getWidth();
                // animated item textures are vertical strips: sample the first frame only
                int height = Math.min(image.getHeight(), width);
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int abgr = image.getPixelRGBA(x, y);
                        if (((abgr >>> 24) & 0xFF) < 128) { // NativeImage packs pixels as ABGR
                            continue;
                        }
                        r += abgr & 0xFF;
                        g += (abgr >>> 8) & 0xFF;
                        b += (abgr >>> 16) & 0xFF;
                        n++;
                    }
                }
            }
            if (n == 0) {
                return FALLBACK;
            }
            // averaged sprites come out muddy; push the saturation back up so the ring reads as
            // the pack's colour rather than as a brownish blend of its outline and highlights
            return saturate((int) (r / n), (int) (g / n), (int) (b / n), 1.45f);
        } catch (IOException | RuntimeException e) {
            return FALLBACK;
        }
    }

    private static int saturate(int r, int g, int b, float factor) {
        float lum = 0.299f * r + 0.587f * g + 0.114f * b;
        int nr = clamp(Math.round(lum + (r - lum) * factor));
        int ng = clamp(Math.round(lum + (g - lum) * factor));
        int nb = clamp(Math.round(lum + (b - lum) * factor));
        // lift very dark results so the tinted (white) holder texture stays visible
        if (0.299f * nr + 0.587f * ng + 0.114f * nb < 70) {
            nr = clamp(nr + 50);
            ng = clamp(ng + 50);
            nb = clamp(nb + 50);
        }
        return (nr << 16) | (ng << 8) | nb;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
