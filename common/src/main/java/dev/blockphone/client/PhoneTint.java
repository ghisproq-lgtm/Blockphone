package dev.blockphone.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.blockphone.Blockphone;
import dev.blockphone.PhoneColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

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
}
