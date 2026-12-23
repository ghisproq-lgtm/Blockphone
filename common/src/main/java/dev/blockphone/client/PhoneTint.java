package dev.blockphone.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.blockphone.Blockphone;
import dev.blockphone.PhoneColor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
//? if >=26.4 {
/*import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.world.item.ItemDisplayContext;
*///?} else {
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
//?}

import java.util.ArrayList;
import java.util.List;

/**
 * Zeichnet das 3D-Gehaeuse (item/phone_body) in der Farbe des Handys. Modell und Textur bleiben
 * unveraendert: fuer gefaerbte Handys nimmt jede Flaeche dieselbe Stelle aus der hellen Vorlage
 * item/phone_body_tint und wird mit der Farbe multipliziert. Der Bildschirm wird nie gefaerbt.
 * Handys ohne Farbe werden genau wie frueher gezeichnet.
 */
public final class PhoneTint {
    private PhoneTint() {}

    private static final ResourceLocation BODY_TEX = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_body");
    private static final ResourceLocation TINT_TEX = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_body_tint");

//? if >=26.4 {
/*    record BakedBody(ItemQuads original, ItemQuads tinted, ItemQuads untinted) {}

    private static volatile BakedBody bakedBody;

    static void bakeBody(List<BakedQuad> all, MaterialBaker materials) {
        // Beim Modellaufbau sind die Sprites vorbereitet, der Live-Atlas aber noch nicht geladen.
        TextureAtlasSprite tintSprite = materials.get(new Material(TINT_TEX), () -> "blockphone:item/phone_body").sprite();
        List<BakedQuad> t = new ArrayList<>();
        List<BakedQuad> p = new ArrayList<>();
        for (BakedQuad q : all) {
            BakedQuad.MaterialInfo mi = q.materialInfo();
            TextureAtlasSprite src = mi.sprite();
            if (!src.contents().name().equals(BODY_TEX)) {
                p.add(q);
                continue;
            }
            float du = src.getU1() - src.getU0(), dv = src.getV1() - src.getV0();
            float su = 0, sv = 0;
            for (int i = 0; i < 4; i++) {
                long uv = q.packedUV(i);
                su += (UVPair.unpackU(uv) - src.getU0()) / du;
                sv += (UVPair.unpackV(uv) - src.getV0()) / dv;
            }
            // Bildschirm (links unten in der Textur) nicht faerben
            if (su / 4 < 0.5f && sv / 4 > 0.5f) {
                p.add(q);
                continue;
            }
            if (!tintSprite.contents().name().equals(TINT_TEX)
                    || !tintSprite.atlasLocation().equals(src.atlasLocation())) {
                p.add(q);
                continue;
            }
            TextureAtlasSprite sprite = tintSprite;
            long[] uvs = new long[4];
            for (int i = 0; i < 4; i++) {
                long uv = q.packedUV(i);
                float lu = (UVPair.unpackU(uv) - src.getU0()) / du;
                float lv = (UVPair.unpackV(uv) - src.getV0()) / dv;
                uvs[i] = UVPair.pack(
                        sprite.getU0() + lu * (sprite.getU1() - sprite.getU0()),
                        sprite.getV0() + lv * (sprite.getV1() - sprite.getV0()));
            }
            BakedQuad.MaterialInfo tmi = new BakedQuad.MaterialInfo(
                    sprite, mi.layer(), mi.itemRenderType(), mi.itemGlintRenderType(),
                    mi.itemGlintSpecialRenderType(), 1, mi.shadeDirectionOverride(), mi.lightEmission());
            t.add(new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(),
                    uvs[0], uvs[1], uvs[2], uvs[3], q.direction(), tmi));
        }
        bakedBody = new BakedBody(ItemQuads.split(all), ItemQuads.split(t), ItemQuads.split(p));
    }

    public static void submitBody(ItemStack stack, ItemDisplayContext ctx, PoseStack pose,
                                  SubmitNodeCollector collector, int light, int overlay) {
        BakedBody b = bakedBody;
        if (b == null) return;
        int tint = PhoneColor.tint(stack);
        if (tint == -1) {
            collector.submitItem(pose, ctx, light, overlay, 0, new int[0], b.original(), ItemStackRenderState.FoilType.NONE);
            return;
        }
        // Umgefaerbte Flaechen nutzen tintIndex 1, unveraenderte Flaechen tintIndex -1 (in untinted())
        int argb = 0xFF000000 | tint;
        collector.submitItem(pose, ctx, light, overlay, 0, new int[]{-1, argb}, b.tinted(), ItemStackRenderState.FoilType.NONE);
        if (!b.untinted().isEmpty()) {
            collector.submitItem(pose, ctx, light, overlay, 0, new int[0], b.untinted(), ItemStackRenderState.FoilType.NONE);
        }
    }
*///?} else {
    // Vorbereitete Flaechen, neu gebaut wenn sich Modell oder Textur aendern (Ressourcen neu geladen)
    private static BakedModel cachedModel;
    private static TextureAtlasSprite cachedSprite;
    private static List<BakedQuad> tinted = List.of();
    private static List<BakedQuad> plain = List.of();

    /** Gehaeuse an der aktuellen Stelle zeichnen (wie renderModelLists, nur eingefaerbt). */
    public static void renderBody(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel body = ClientPlatform.model(PhoneItemRenderer.BODY_MODEL);
        VertexConsumer vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
        int tint = PhoneColor.tint(stack);
        if (tint == -1) {
            mc.getItemRenderer().renderModelLists(body, stack, light, overlay, pose, vc);
            return;
        }
        prepare(mc, body);
        float r = ((tint >> 16) & 0xFF) / 255f, g = ((tint >> 8) & 0xFF) / 255f, b = (tint & 0xFF) / 255f;
        PoseStack.Pose last = pose.last();
        for (BakedQuad q : tinted) vc.putBulkData(last, q, r, g, b, 1f, light, overlay);
        for (BakedQuad q : plain) vc.putBulkData(last, q, 1f, 1f, 1f, 1f, light, overlay);
    }

    private static void prepare(Minecraft mc, BakedModel body) {
        TextureAtlasSprite sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(TINT_TEX);
        if (body == cachedModel && sprite == cachedSprite) return;
        List<BakedQuad> all = new ArrayList<>();
        RandomSource rand = RandomSource.create();
        for (Direction d : Direction.values()) {
            rand.setSeed(42L);
            all.addAll(body.getQuads(null, d, rand));
        }
        rand.setSeed(42L);
        all.addAll(body.getQuads(null, null, rand));

        List<BakedQuad> t = new ArrayList<>(), p = new ArrayList<>();
        int stride = DefaultVertexFormat.BLOCK.getVertexSize() / 4;
        int uvAt = DefaultVertexFormat.BLOCK.getOffset(com.mojang.blaze3d.vertex.VertexFormatElement.UV0) / 4;
        for (BakedQuad q : all) {
            TextureAtlasSprite src = q.getSprite();
            if (!src.contents().name().equals(BODY_TEX)) {
                p.add(q);
                continue;
            }
            int[] v = q.getVertices().clone();
            float du = src.getU1() - src.getU0(), dv = src.getV1() - src.getV0();
            float su = 0, sv = 0;
            for (int i = 0; i < 4; i++) {
                su += (Float.intBitsToFloat(v[i * stride + uvAt]) - src.getU0()) / du;
                sv += (Float.intBitsToFloat(v[i * stride + uvAt + 1]) - src.getV0()) / dv;
            }
            // Bildschirm (links unten in der Textur) nicht faerben
            if (su / 4 < 0.5f && sv / 4 > 0.5f) {
                p.add(q);
                continue;
            }
            for (int i = 0; i < 4; i++) {
                float lu = (Float.intBitsToFloat(v[i * stride + uvAt]) - src.getU0()) / du;
                float lv = (Float.intBitsToFloat(v[i * stride + uvAt + 1]) - src.getV0()) / dv;
                v[i * stride + uvAt] = Float.floatToRawIntBits(sprite.getU0() + lu * (sprite.getU1() - sprite.getU0()));
                v[i * stride + uvAt + 1] = Float.floatToRawIntBits(sprite.getV0() + lv * (sprite.getV1() - sprite.getV0()));
            }
            t.add(ClientPlatform.tint(v, q, sprite));
        }
        tinted = t;
        plain = p;
        cachedModel = body;
        cachedSprite = sprite;
    }
//?}
}
