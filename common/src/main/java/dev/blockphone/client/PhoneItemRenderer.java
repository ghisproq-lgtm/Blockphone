package dev.blockphone.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.blockphone.Blockphone;
import dev.blockphone.api.client.GameClock;
import dev.blockphone.net.Payloads.Note;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.4 {
/*import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import dev.blockphone.PhoneColor;
import net.minecraft.client.color.item.Constant;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
*///?} else {
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
//?}
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
//? if >=26.4 {
/*import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
*///?}

/**
 * Zeichnet das Handy als 3D-Objekt (Modell item/phone_body) und darauf einen
 * lebenden Bildschirm: Sperrbildschirm mit Mitteilungen, eingehende/ausgehende
 * Anrufe und den Videoanruf mit Kamerabild. Fremde Handys zeigen den Zustand,
 * den der Server fuer ihren Besitzer schickt.
 */
//? if >=26.4 {
/*public class PhoneItemRenderer {
    private static final ResourceLocation PHONE_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone");
    private static final ResourceLocation BODY_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_body");
    private static final ResourceLocation ICON_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_icon");
    private static final ResourceLocation ICON_TINT_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_icon_tint");
    private static final ResourceLocation WHITE_TEX = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "dynamic/white");
    private static boolean whiteReady;
*///?} else {
public class PhoneItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ModelResourceLocation BODY_MODEL = ClientPlatform.standalone(
            ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_body"));
    public static final ModelResourceLocation ICON_MODEL = ClientPlatform.standalone(
            ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_icon"));
    /** Inventar-Symbol fuer gefaerbte Handys: wie phone_icon, dazu der Rahmen als Ebene 1 zum Einfaerben. */
    public static final ModelResourceLocation ICON_TINT_MODEL = ClientPlatform.standalone(
            ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "item/phone_icon_tint"));
//?}

    // Bildschirmflaeche im Modell (Blockeinheiten 0..1), passend zu phone_body.json
    private static final float SX0 = 5.4f / 16f;
    private static final float SX1 = 10.6f / 16f;
    private static final float SY0 = 2.4f / 16f;
    private static final float SY1 = 13.6f / 16f;
    private static final float SZ = 8.55f / 16f + 0.0004f;

    // Bildschirm in "Schrift-Pixeln": 80 breit
    static final float W = 80f;
    private static final float S = (SX1 - SX0) / W;
    static final float H = (SY1 - SY0) / S;

//? if >=26.4 {
/*    private static final int FULL = LightCoordsUtil.FULL_BRIGHT;
*///?} else {
    private static final int FULL = LightTexture.FULL_BRIGHT;
//?}
    private static final int WHITE = 0xFFFFFFFF;

    /** Welcher Spieler gerade gezeichnet wird (gesetzt in RenderPlayerEvent). */
    private static final Deque<Player> HOLDERS = new ArrayDeque<>();

    public static void pushHolder(Player p) { HOLDERS.push(p); }
    public static void popHolder() { if (!HOLDERS.isEmpty()) HOLDERS.pop(); }

//? if >=26.4 {
/*    private static ResourceLocation whiteTex() {
        if (!whiteReady) {
            NativeImage img = new NativeImage(1, 1, false);
            img.setPixel(0, 0, 0xFFFFFFFF);
            PhoneImageTexture.register(WHITE_TEX, img).upload();
            whiteReady = true;
        }
        return WHITE_TEX;
    }

    private record RenderArg(ItemStack stack, ItemDisplayContext ctx, UUID holderId, boolean self,
                             AbstractClientPlayer selfPlayer, boolean leftHand, boolean filming, boolean flip) {}

    public static final class Unbaked implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

        @Override
        public MapCodec<? extends ItemModel.Unbaked> type() { return MAP_CODEC; }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(PHONE_ID);
            resolver.markDependency(BODY_ID);
            resolver.markDependency(ICON_ID);
            resolver.markDependency(ICON_TINT_ID);
        }

        @Override
        public ItemModel bake(ItemModel.BakingContext ctx, Matrix4fc transform) {
            ModelBaker baker = ctx.blockModelBaker();
            ResolvedModel propsModel = baker.getModel(PHONE_ID);
            ModelRenderProperties props = ModelRenderProperties.fromResolvedModel(baker, propsModel, propsModel.getTopTextureSlots());

            ResolvedModel bodyModel = baker.getModel(BODY_ID);
            QuadCollection bodyQuads = bodyModel.bakeTopGeometry(bodyModel.getTopTextureSlots(), baker, BlockModelRotation.IDENTITY);
            PhoneTint.bakeBody(bodyQuads.getAll(), baker.materials());

            ItemModel iconModel = new CuboidItemModelWrapper.Unbaked(ICON_ID, Optional.empty(), List.of()).bake(ctx, transform);
            ItemTintSource keep = new Constant(-1);
            ItemTintSource colorTint = new ItemTintSource() {
                @Override
                public int calculate(ItemStack stack, ClientLevel level, LivingEntity entity) {
                    int t = PhoneColor.tint(stack);
                    return t != -1 ? (0xFF000000 | t) : -1;
                }

                @Override
                public MapCodec<? extends ItemTintSource> type() { return Constant.MAP_CODEC; }
            };
            ItemModel iconTintModel = new CuboidItemModelWrapper.Unbaked(ICON_TINT_ID, Optional.empty(), List.of(keep, colorTint)).bake(ctx, transform);

            Vector3fc[] extents = CuboidItemModelWrapper.computeExtents(bodyQuads.getAll());
            PhoneSpecial special = new PhoneSpecial(extents);
            return new PhoneItemModel(iconModel, iconTintModel, props, transform, extents, special);
        }
    }

    private static final class PhoneItemModel implements ItemModel {
        private final ItemModel iconModel, iconTintModel;
        private final ModelRenderProperties props;
        private final Matrix4fc transform;
        private final Vector3fc[] extents;
        private final PhoneSpecial special;

        PhoneItemModel(ItemModel iconModel, ItemModel iconTintModel, ModelRenderProperties props,
                       Matrix4fc transform, Vector3fc[] extents, PhoneSpecial special) {
            this.iconModel = iconModel;
            this.iconTintModel = iconTintModel;
            this.props = props;
            this.transform = transform;
            this.extents = extents;
            this.special = special;
        }

        @Override
        public void update(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
                           ItemDisplayContext ctx, ClientLevel level, ItemOwner owner, int seed) {
            if (ctx == ItemDisplayContext.GUI) {
                (PhoneColor.get(stack) != null ? iconTintModel : iconModel)
                        .update(state, stack, resolver, ctx, level, owner, seed);
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            LivingEntity holder = owner != null ? owner.asLivingEntity() : HOLDERS.peek();
            boolean firstPerson = ctx.firstPerson();
            boolean thirdPerson = ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            boolean leftHand = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            boolean filming = holder != null && ArmPoses.isFilming(holder);
            boolean self = firstPerson || holder == null || holder == mc.player;
            UUID holderId = holder != null ? holder.getUUID() : (mc.player != null && firstPerson ? mc.player.getUUID() : null);
            AbstractClientPlayer selfPlayer = firstPerson
                    ? (holder instanceof AbstractClientPlayer p ? p : mc.player) : null;
            boolean flip = thirdPerson; // Die Display-Seite bleibt beim Wechsel in den Anruf stabil.

            state.appendModelIdentityElement(this);
            state.setAnimated();
            ItemStackRenderState.LayerRenderState layer = state.newLayer();
            layer.setExtents(() -> extents);
            layer.setLocalTransform(transform);
            props.applyToLayer(layer, ctx);
            layer.setupSpecialModel(special, new RenderArg(
                    stack.copy(), ctx, holderId, self, selfPlayer, leftHand, filming, flip));
        }
    }

    private static final class PhoneSpecial implements SpecialModelRenderer<RenderArg> {
        private final Vector3fc[] extents;

        PhoneSpecial(Vector3fc[] extents) { this.extents = extents; }

        @Override
        public RenderArg extractArgument(ItemStack stack) { return null; }

        @Override
        public void getExtents(Consumer<Vector3fc> consumer) {
            for (Vector3fc v : extents) consumer.accept(v);
        }

        @Override
        public void submit(RenderArg arg, PoseStack pose, SubmitNodeCollector collector,
                           int light, int overlay, boolean hasFoil, int outline) {
            if (arg == null) return;
            Minecraft mc = Minecraft.getInstance();
            boolean thirdPerson = arg.ctx() == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    || arg.ctx() == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            boolean firstPerson = arg.ctx().firstPerson();
            if (thirdPerson && SelfieCamera.hideOwnPhone() && arg.self()) return;

            if (firstPerson && arg.selfPlayer() != null) {
                FirstPersonArm.submit(arg.selfPlayer(), arg.leftHand(), arg.filming(), pose, collector, light);
            }

            pose.pushPose();
            if (arg.flip()) {
                pose.translate(0.5f, 0.5f, 0.5f);
                pose.rotateDegrees(com.mojang.math.Axis.YP, 180);
                pose.translate(-0.5f, -0.5f, -0.5f);
            }
            try {
                PhoneTint.submitBody(arg.stack(), arg.ctx(), pose, collector, light, overlay);
                if (!firstPerson && !thirdPerson) return;

                pose.pushPose();
                pose.translate(SX0, SY1, SZ);
                pose.scale(S, -S, S);
                UUID id = arg.self() ? (mc.player != null ? mc.player.getUUID() : null) : arg.holderId();
                Tex screen = id != null ? HandScreens.get(id, arg.self()) : null;
                if (screen != null) {
                    drawScreenImage(pose, collector, screen);
                } else {
                    Player holder = arg.holderId() != null && mc.level != null ? mc.level.getPlayerByUUID(arg.holderId()) : null;
                    PhoneView view = arg.self() ? PhoneView.forSelf() : (holder != null ? PhoneView.of(holder) : null);
                    if (view != null) {
                        Canvas c = new Canvas(mc.font);
                        drawScreen(c, view);
                        c.flush(pose, collector);
                    }
                }
                pose.popPose();
            } finally {
                pose.popPose();
            }
        }
    }

    private static void drawScreenImage(PoseStack pose, SubmitNodeCollector collector, Tex tex) {
        collector.submitCustomGeometry(pose, RenderTypes.text(tex.id()), (entry, vc) -> {
            Matrix4f m = entry.pose();
            float v0 = tex.v(0), v1 = tex.v(1);
            vc.addVertex(m, 0, 0, 0).setColor(WHITE).setUv(0, v0).setLight(FULL);
            vc.addVertex(m, 0, H, 0).setColor(WHITE).setUv(0, v1).setLight(FULL);
            vc.addVertex(m, W, H, 0).setColor(WHITE).setUv(1, v1).setLight(FULL);
            vc.addVertex(m, W, 0, 0).setColor(WHITE).setUv(1, v0).setLight(FULL);
        });
    }
*///?} else {
    public PhoneItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer itemRenderer = mc.getItemRenderer();

        if (context == ItemDisplayContext.GUI) {
            BakedModel icon = ClientPlatform.model(
                    dev.blockphone.PhoneColor.get(stack) != null ? ICON_TINT_MODEL : ICON_MODEL);
            itemRenderer.renderModelLists(icon, stack, light, overlay, pose,
                    buffers.getBuffer(Sheets.cutoutBlockSheet()));
            return;
        }

        boolean thirdPersonCtx = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        if (thirdPersonCtx && SelfieCamera.hideOwnPhone() && HOLDERS.peek() == mc.player) return;

        // Beim Filmen ist der Arm nach vorne gestreckt: dann zeigt der Bildschirm zum Spieler,
        // die Rueckseite mit der Kamera nach aussen (Handy um die eigene Hochachse drehen).
        if (context.firstPerson() && mc.player != null) {
            FirstPersonArm.render(mc.player, context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                    ArmPoses.isFilming(mc.player), pose, buffers, light);
        }

        // In Third-Person muss das Display dem Spieler zugewandt sein.
        // Beim Filmen ist diese Drehung bereits Teil der ausgestreckten Armhaltung.
        boolean flip = thirdPersonCtx && (HOLDERS.peek() == null || !ArmPoses.isFilming(HOLDERS.peek()));
        pose.pushPose();
        if (flip) {
            pose.translate(0.5f, 0.5f, 0.5f);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
            pose.translate(-0.5f, -0.5f, -0.5f);
        }
        try {
            renderPhone(stack, context, pose, buffers, light, overlay, mc, itemRenderer);
        } finally {
            pose.popPose();
        }
    }

    private void renderPhone(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay, Minecraft mc, ItemRenderer itemRenderer) {

        PhoneTint.renderBody(stack, pose, buffers, light, overlay);

        boolean firstPerson = context.firstPerson();
        boolean thirdPerson = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        if (!firstPerson && !thirdPerson) return; // auf dem Boden / im Rahmen: Bildschirm aus

        Player holder = HOLDERS.peek();
        boolean self = firstPerson || holder == null || holder == mc.player;

        pose.pushPose();
        pose.translate(SX0, SY1, SZ);
        pose.scale(S, -S, S); // ab hier: x nach rechts, y nach unten, Einheit = Schrift-Pixel

        // Scharf: fertiges Pixel-Bild (harte Pixel, wird nur ab und zu neu gezeichnet)
        Tex screen = HandScreens.get(self ? (mc.player != null ? mc.player.getUUID() : null) : holder.getUUID(), self);
        if (screen != null) {
            drawScreenImage(pose, buffers, screen);
        } else {
            PhoneView view = self ? PhoneView.forSelf() : PhoneView.of(holder);
            if (view != null) {
                Canvas c = new Canvas(mc.font);
                drawScreen(c, view);
                c.flush(pose, buffers);
            }
        }
        pose.popPose();
    }

    /** Fertiges Bildschirm-Bild auf die ganze Bildschirmflaeche legen. */
    private static void drawScreenImage(PoseStack pose, MultiBufferSource buffers, Tex tex) {
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.text(tex.id()));
        float v0 = tex.v(0), v1 = tex.v(1);
        vc.addVertex(m, 0, 0, 0).setColor(WHITE).setUv(0, v0).setLight(FULL);
        vc.addVertex(m, 0, H, 0).setColor(WHITE).setUv(0, v1).setLight(FULL);
        vc.addVertex(m, W, H, 0).setColor(WHITE).setUv(1, v1).setLight(FULL);
        vc.addVertex(m, W, 0, 0).setColor(WHITE).setUv(1, v0).setLight(FULL);
    }
//?}

    static void drawScreen(Canvas c, PhoneView v) {
        switch (v.state()) {
            case RINGING_IN -> drawIncoming(c, v);
            case RINGING_OUT -> drawOutgoing(c, v);
            case ACTIVE -> drawActive(c, v);
            case NONE -> drawLock(c, v);
            default -> drawFinal(c, v);
        }
    }

    // ------------------------------------------------------------ Sperrbildschirm

    private static void drawLock(Canvas c, PhoneView v) {
        c.rect(0, 0, W, H, 0, 0xFF3A6EA5, 0xFF9B5DE5);
        drawStatusBar(c, false);

        c.text(GameClock.hhmm(), W / 2, 15, 2.6f, WHITE, true);
        c.text(GameClock.dayLabel(GameClock.now()), W / 2, 41, 0.6f, 0xE6FFFFFF, true);

        if (v.notes().isEmpty()) {
            c.text(I18n.get("phone.blockphone.no_notifications"), W / 2, 80, 0.7f, 0xCCFFFFFF, true);
        }
        float y = 54;
        for (Note n : v.notes()) {
            drawCard(c, n, y);
            y += 33;
        }
        drawHomeBar(c);
    }

    private static void drawCard(Canvas c, Note n, float y) {
        boolean call = n.type() == Note.CALL;
        boolean fromApp = n.type() == Note.APP;
        c.rect(4, y, W - 4, y + 30, 1, 0xE6F2F2F7, 0xE6F2F2F7);
        int iconColor = fromApp ? (n.color() | 0xFF000000) : call ? 0xFF34C759 : 0xFF0A84FF;
        c.rect(7, y + 4, 14, y + 11, 2, iconColor, iconColor);
        c.rect(9, y + 6, 12, y + 9, 3, WHITE, WHITE);

        String app = fromApp ? n.app().toUpperCase(locale())
                : I18n.get(call ? "phone.blockphone.app_facetime" : "phone.blockphone.app_messages");
        c.text(c.fit(app, 44, 0.55f), 17, y + 5, 0.55f, 0xFF6E6E73, false);
        c.textRight(n.time(), W - 7, y + 5, 0.55f, 0xFF6E6E73);

        String title = fromApp && n.title().isEmpty() ? I18n.get("phone.blockphone.new_notification") : n.title();
        c.text(c.fit(title, 66, 0.7f), 7, y + 14, 0.7f, 0xFF000000, false);
        String body = call && n.text().isEmpty() ? I18n.get("phone.blockphone.missed_call") : n.text();
        c.text(c.fit(body, 66, 0.6f), 7, y + 22, 0.6f, 0xFF3A3A3C, false);
    }

    // ------------------------------------------------------------ Anrufe

    /** Eingehend: eigenes Kamerabild abgedunkelt, darueber Bild und Name des Anrufers. */
    private static void drawIncoming(Canvas c, PhoneView v) {
        Tex self = selfVideo(v);
        Tex caller = partnerVideo(v);
        c.rect(0, 0, W, H, 0, 0xFF3A3A3C, 0xFF0B0B0C);
        if (self != null) c.image(self, 0, 0, W, H, 0, 0, 1, 1);
        c.rect(0, 0, W, H, 1, 0xB0000000, 0xD0000000);
        drawStatusBar(c, true);

        // Kopf des Anrufers in einem Rahmen
        c.rect(23, 19, 57, 53, 2, 0xFFFFFFFF, 0xFFFFFFFF);
        if (caller != null) c.image(caller, 24, 20, 56, 52, 0.1f, 0.15f, 0.9f, 0.55f, 3);
        else c.rect(24, 20, 56, 52, 3, 0xFF8E8E93, 0xFF8E8E93);

        c.text(c.fit(v.title(), 76, 1.0f), W / 2, 60, 1.0f, WHITE, true);
        String kind = v.group() ? I18n.get("phone.blockphone.group_facetime", v.peers().size() + 1)
                : I18n.get("phone.blockphone.facetime_video");
        c.text(c.fit(kind, 76, 0.6f), W / 2, 72, 0.6f, 0xFFAEAEB2, true);
        if ((System.currentTimeMillis() / 600) % 2 == 0) {
            c.text(I18n.get("phone.blockphone.incoming"), W / 2, 84, 0.55f, 0xFFAEAEB2, true);
        }

        float by = H - 32;
        drawRedButton(c, 20, by);
        c.circle(60, by, 9, 4, 0xFF34C759);
        c.rect(56, by - 3, 62, by + 3, 5, WHITE, WHITE);
        c.rect(62, by - 1.5f, 65, by + 1.5f, 5, WHITE, WHITE);
        String decline = I18n.get("phone.blockphone.decline");
        String accept = I18n.get("phone.blockphone.accept");
        if (v.own()) {
            decline += " [" + BlockphoneClient.DECLINE.getTranslatedKeyMessage().getString() + "]";
            accept += " [" + BlockphoneClient.ACCEPT.getTranslatedKeyMessage().getString() + "]";
        }
        c.text(decline, 20, by + 12, 0.5f, WHITE, true);
        c.text(accept, 60, by + 12, 0.5f, WHITE, true);
        drawHomeBar(c);
    }

    /** Ausgehend: eigenes Kamerabild gross, oben wer angerufen wird. */
    private static void drawOutgoing(Canvas c, PhoneView v) {
        Tex self = selfVideo(v);
        c.rect(0, 0, W, H, 0, 0xFF3A3A3C, 0xFF0B0B0C);
        if (self != null) c.image(self, 0, 0, W, H, 0, 0, 1, 1);
        c.rect(0, 0, W, 40, 1, 0xC0000000, 0x00000000);
        drawStatusBar(c, true);
        c.text(c.fit(v.title(), 76, 1.0f), W / 2, 13, 1.0f, WHITE, true);
        String dots = ".".repeat((int) (System.currentTimeMillis() / 400 % 4));
        c.text(I18n.get("phone.blockphone.calling") + dots, W / 2, 25, 0.6f, 0xFFD1D1D6, true);
        drawHangUp(c, v);
        drawHomeBar(c);
    }

    /** Im Gespraech: Kamerabild des Partners gross, eigenes klein in der Ecke (Gruppe: Kacheln). */
    private static void drawActive(Canvas c, PhoneView v) {
        if (v.group()) {
            drawGroup(c, v);
            return;
        }
        PhoneView.Peer main = v.main();
        boolean partnerCamOff = main != null && main.cameraOff();
        Tex partner = partnerCamOff ? null : partnerVideo(v);
        Tex self = v.cameraOff() ? null : selfVideo(v);
        c.rect(0, 0, W, H, 0, 0xFF3A3A3C, 0xFF0B0B0C);
        if (partner != null) c.image(partner, 0, 0, W, H, 0, 0, 1, 1);
        if (partnerCamOff) drawCameraOff(c, v.partnerName(), 0, 0, W, H, 1);
        c.rect(0, 0, W, 36, 1, 0xA0000000, 0x00000000);
        drawStatusBar(c, true);
        c.text(c.fit(v.partnerName(), 46, 0.75f), 5, 13, 0.75f, WHITE, false);
        c.text(v.timer(), 5, 23, 0.6f, 0xFFD1D1D6, false);
        if (VideoCache.isBackCamera(v.partner())) {
            c.text(I18n.get("phone.blockphone.back_camera"), 5, 31, 0.5f, 0xFFFFD60A, false);
        }
        if (!partnerCamOff && VideoCache.get(v.partner()) == null) {
            // noch kein echtes Kamerabild angekommen
            c.rect(0, H / 2f - 8, W, H / 2f + 8, 2, 0x90000000, 0x90000000);
            c.text(I18n.get("phone.blockphone.connecting"), W / 2f, H / 2f - 3, 0.6f, WHITE, true);
        }

        // eigenes Bild
        c.rect(53.5f, 11.5f, 76.5f, 60.5f, 2, 0xFFFFFFFF, 0xFFFFFFFF);
        if (self != null) c.image(self, 54, 12, 76, 60, 0.05f, 0.05f, 0.95f, 0.95f, 3);
        else c.rect(54, 12, 76, 60, 3, 0xFF3A3A3C, 0xFF3A3A3C);
        boolean selfBack = v.own() ? SelfieCamera.isBackCamera() : VideoCache.isBackCamera(v.holder());
        String camLabel = I18n.get(selfBack ? "phone.blockphone.back_camera" : "phone.blockphone.front_camera");
        if (v.own()) camLabel += " [" + BlockphoneClient.SWITCH_CAMERA.getTranslatedKeyMessage().getString() + "]";
        c.text(c.fit(camLabel, 30, 0.45f), 65, 63, 0.45f, WHITE, true);

        drawHangUp(c, v);
        drawHomeBar(c);
    }

    /** Gruppenanruf: Kacheln fuer alle (der erste gross, wenn es ungerade viele sind), eigenes Bild zuletzt. */
    private static void drawGroup(Canvas c, PhoneView v) {
        c.rect(0, 0, W, H, 0, 0xFF1C1C1E, 0xFF0B0B0C);
        drawStatusBar(c, true);
        int n = v.peers().size() + 1;
        int rows = (n + 1) / 2;
        float top = 11, bottom = H - 38, gap = 1.5f;
        float th = (bottom - top - gap * (rows - 1)) / rows;
        int i = 0;
        for (int r = 0; r < rows; r++) {
            boolean full = n % 2 == 1 && r == 0;
            int cols = full ? 1 : 2;
            float tw = full ? W : (W - gap) / 2;
            for (int col = 0; col < cols && i < n; col++, i++) {
                float x0 = col * (tw + gap), y0 = top + r * (th + gap);
                if (i < v.peers().size()) {
                    drawPeerTile(c, v.peers().get(i), x0, y0, x0 + tw, y0 + th);
                } else {
                    Tex self = v.cameraOff() ? null : selfVideo(v);
                    if (self != null) tileImage(c, self, x0, y0, x0 + tw, y0 + th);
                    else drawCameraOff(c, v.holderName(), x0, y0, x0 + tw, y0 + th, 1);
                }
            }
        }
        c.text(v.timer(), 4, H - 33, 0.55f, 0xFFD1D1D6, false);
        drawHangUp(c, v);
        drawHomeBar(c);
    }

    private static void drawPeerTile(Canvas c, PhoneView.Peer p, float x0, float y0, float x1, float y1) {
        c.rect(x0, y0, x1, y1, 0, 0xFF3A3A3C, 0xFF2C2C2E);
        if (p.ringing()) {
            drawCameraOff(c, p.name(), x0, y0, x1, y1, 1);
            if ((System.currentTimeMillis() / 600) % 2 == 0) {
                c.text(I18n.get("phone.blockphone.ringing"), (x0 + x1) / 2, y1 - 7, 0.42f, 0xFFAEAEB2, true);
            }
            return;
        }
        Tex video = p.cameraOff() ? null : peerVideo(p);
        if (video != null) tileImage(c, video, x0, y0, x1, y1);
        else drawCameraOff(c, p.name(), x0, y0, x1, y1, 1);
        c.rect(x0, y1 - 8, x1, y1, 1, 0x00000000, 0xA0000000);
        c.text(c.fit(p.name(), x1 - x0 - 4, 0.42f), x0 + 2, y1 - 6, 0.42f, WHITE, false);
        if (p.muted()) {
            c.circle(x1 - 4, y0 + 4, 2.6f, 2, 0xFFFF3B30);
            c.rect(x1 - 5.4f, y0 + 3.6f, x1 - 2.6f, y0 + 4.4f, 3, WHITE, WHITE);
        }
    }

    /** Dunkle Kachel mit Anfangsbuchstabe und Name (Kamera aus oder noch kein Bild). */
    private static void drawCameraOff(Canvas c, String name, float x0, float y0, float x1, float y1, float layer) {
        c.rect(x0, y0, x1, y1, layer, 0xFF3A3A3C, 0xFF1C1C1E);
        float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2 - 3;
        float r = Math.min(10, Math.min(x1 - x0, y1 - y0) / 5);
        c.circle(cx, cy, r, layer + 0.5f, 0xFF8E8E93);
        String initial = name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        c.text(initial, cx, cy - r * 0.4f, r / 8f, WHITE, true);
    }

    /** Kamerabild in eine Kachel, passend zugeschnitten (Bilder sind hochkant 1:2, Kopf im oberen Drittel). */
    private static void tileImage(Canvas c, Tex tex, float x0, float y0, float x1, float y1) {
        float aspect = (x1 - x0) / (y1 - y0);
        float u0 = 0, u1 = 1, v0 = 0, v1 = 1;
        if (aspect > 0.5f) {
            float vh = 0.5f / aspect;
            v0 = Math.max(0, Math.min(1 - vh, 0.42f - vh / 2));
            v1 = v0 + vh;
        } else {
            float uw = aspect / 0.5f;
            u0 = 0.5f - uw / 2;
            u1 = u0 + uw;
        }
        c.image(tex, x0, y0, x1, y1, u0, v0, u1, v1);
    }

    private static void drawFinal(Canvas c, PhoneView v) {
        c.rect(0, 0, W, H, 0, 0xFF3A3A3C, 0xFF0B0B0C);
        drawStatusBar(c, true);
        c.circle(W / 2, 42, 13, 1, 0xFF8E8E93);
        String name = v.title() == null ? "" : v.title();
        String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        c.text(initial, W / 2, 36, 1.6f, WHITE, true);
        c.text(c.fit(name, 76, 1.0f), W / 2, 62, 1.0f, WHITE, true);
        String key = switch (v.state()) {
            case BUSY -> "phone.blockphone.state_busy";
            case DECLINED -> "phone.blockphone.state_declined";
            case MISSED -> "phone.blockphone.state_missed";
            case UNAVAILABLE -> "phone.blockphone.state_unavailable";
            default -> "phone.blockphone.state_ended";
        };
        c.text(I18n.get(key), W / 2, 76, 0.65f, 0xFFFF6961, true);
        drawHomeBar(c);
    }

    private static void drawHangUp(Canvas c, PhoneView v) {
        float by = H - 26;
        drawRedButton(c, W / 2, by);
        String label = I18n.get("phone.blockphone.hang_up");
        if (v.own()) label += " [" + BlockphoneClient.DECLINE.getTranslatedKeyMessage().getString() + "]";
        c.text(label, W / 2, by + 12, 0.5f, WHITE, true);
    }

    private static void drawRedButton(Canvas c, float x, float y) {
        c.circle(x, y, 9, 4, 0xFFFF3B30);
        c.rect(x - 5, y - 1.2f, x + 5, y + 1.2f, 5, WHITE, WHITE);
    }

    // ------------------------------------------------------------ Bildquellen

    /** Bild des Gespraechspartners: echtes Kamerabild, sonst Ersatz-Avatar. */
    static Tex partnerVideo(PhoneView v) {
        PhoneView.Peer p = v.main();
        return p == null ? null : peerVideo(p);
    }

    /** Bild eines Teilnehmers: echtes Kamerabild, sonst Ersatz-Avatar. */
    static Tex peerVideo(PhoneView.Peer p) {
        Tex video = VideoCache.get(p.id());
        if (video != null) return video;
        ResourceLocation avatar = AvatarCache.request(p.id(), p.name(), p.pose());
        return avatar == null ? null : new Tex(avatar, true);
    }

    /** Bild des Handy-Besitzers: eigene Kamera bzw. sein gesendetes Bild, sonst Ersatz-Avatar. */
    static Tex selfVideo(PhoneView v) {
        Tex video = v.own() ? SelfieCamera.texture() : VideoCache.get(v.holder());
        if (video != null) return video;
        ResourceLocation avatar = AvatarCache.request(v.holder(), v.holderName(), v.holderPose());
        return avatar == null ? null : new Tex(avatar, true);
    }

    // ------------------------------------------------------------ Teile

    private static void drawStatusBar(Canvas c, boolean dark) {
        c.text(GameClock.hhmm(), 6, 3.5f, 0.6f, WHITE, false);
        c.rect(31, 2.5f, 49, 8, 6, 0xFF000000, 0xFF000000); // Dynamic Island
        c.rect(64, 4, 72, 8, 6, WHITE, WHITE);              // Akku
        c.rect(72, 5, 73, 7, 6, WHITE, WHITE);
    }

    private static void drawHomeBar(Canvas c) {
        c.rect(27, H - 5, 53, H - 3.8f, 6, WHITE, WHITE);
    }

    private static Locale locale() {
        String lang = Minecraft.getInstance().options.languageCode;
        return lang != null && lang.startsWith("de") ? Locale.GERMAN : Locale.ENGLISH;
    }

    /**
     * Sammelt Flaechen, Bilder und Texte und zeichnet sie gruppenweise
     * (Hintergrund, Kamerabilder, Flaechen darueber, Texte).
     */
    static final class Canvas {
        private record Rect(float x0, float y0, float x1, float y1, float layer, int top, int bottom) {}
        private record Image(Tex tex, float x0, float y0, float x1, float y1,
                             float u0, float v0, float u1, float v1, float layer) {}
        private record Text(String text, float x, float y, float scale, int color, boolean centered) {}

        private final Font font;
        private final List<Rect> rects = new ArrayList<>();
        private final List<Image> images = new ArrayList<>();
        private final List<Text> texts = new ArrayList<>();

        Canvas(Font font) { this.font = font; }

        void rect(float x0, float y0, float x1, float y1, float layer, int top, int bottom) {
            rects.add(new Rect(snap(x0), snap(y0), snap(x1), snap(y1), layer, top, bottom));
        }

        /**
         * Raster in Bildpunkten pro Schrift-Pixel, wenn in ein fertiges Bild gezeichnet wird
         * (0 = frei wie frueher). Dann liegen Kanten auf ganzen Bildpunkten und Schrift-Pixel sind
         * immer ganze Bildpunkte gross.
         */
        int grid;

        private float snap(float v) {
            return grid > 0 ? Math.round(v * grid) / (float) grid : v;
        }

        /** Schriftgroesse so runden, dass ein Schrift-Pixel ganze Bildpunkte gross ist. */
        private float snapScale(float scale) {
            return grid > 0 ? Math.max(1, Math.round(scale * grid)) / (float) grid : scale;
        }

        /** Kamerabild; u/v von 0 bis 1 (oben links = 0,0). */
        void image(Tex tex, float x0, float y0, float x1, float y1,
                   float u0, float v0, float u1, float v1) {
            image(tex, x0, y0, x1, y1, u0, v0, u1, v1, 0.5f);
        }

        void image(Tex tex, float x0, float y0, float x1, float y1,
                   float u0, float v0, float u1, float v1, float layer) {
            images.add(new Image(tex, x0, y0, x1, y1, u0, v0, u1, v1, layer));
        }

        void circle(float cx, float cy, float r, float layer, int color) {
            if (grid > 0) {
                // treppig wie die Kreise im Handy-Menue: Stufen von einem halben Schrift-Pixel
                float step = 0.5f;
                int rows = Math.max(2, Math.round(2 * r / step));
                float y0 = snap(cy - rows * step / 2);
                for (int i = 0; i < rows; i++) {
                    float mid = (i + 0.5f) * step - rows * step / 2;
                    float half = Math.round((float) Math.sqrt(Math.max(0, r * r - mid * mid)) / step) * step;
                    rects.add(new Rect(snap(cx - half), y0 + i * step, snap(cx + half), y0 + (i + 1) * step, layer, color, color));
                }
                return;
            }
            int strips = 16;
            for (int i = 0; i < strips; i++) {
                float ya = cy - r + 2 * r * i / strips;
                float yb = cy - r + 2 * r * (i + 1) / strips;
                float mid = (ya + yb) / 2 - cy;
                float half = (float) Math.sqrt(Math.max(0, r * r - mid * mid));
                rect(cx - half, ya, cx + half, yb, layer, color, color);
            }
        }

        void text(String text, float x, float y, float scale, int color, boolean centered) {
            scale = snapScale(scale);
            if (centered) x -= font.width(text) * scale / 2f;
            texts.add(new Text(text, snap(x), snap(y), scale, color, false));
        }

        void textRight(String text, float right, float y, float scale, int color) {
            scale = snapScale(scale);
            texts.add(new Text(text, snap(right - font.width(text) * scale), snap(y), scale, color, false));
        }

        /** Kuerzt den Text auf maxWidth (Bildschirm-Einheiten) mit "...". */
        String fit(String text, float maxWidth, float scale) {
            if (text == null) return "";
            scale = snapScale(scale);
            int max = (int) (maxWidth / scale);
            if (font.width(text) <= max) return text;
            String dots = "...";
            return font.plainSubstrByWidth(text, max - font.width(dots)) + dots;
        }

//? if >=26.4 {
/*        void drawGui(GuiGraphics g) {
            int k = Math.max(1, grid);
            List<Float> layers = new ArrayList<>();
            for (Rect r : rects) if (!layers.contains(r.layer)) layers.add(r.layer);
            for (Image i : images) if (!layers.contains(i.layer)) layers.add(i.layer);
            layers.sort(Float::compare);

            for (float layer : layers) {
                for (Rect r : rects) {
                    if (r.layer != layer) continue;
                    g.pose().pushMatrix();
                    g.pose().scale(1f / k, 1f / k);
                    g.fillGradient(Math.round(r.x0 * k), Math.round(r.y0 * k),
                            Math.round(r.x1 * k), Math.round(r.y1 * k), r.top, r.bottom);
                    g.pose().popMatrix();
                }
                for (Image i : images) {
                    if (i.layer != layer) continue;
                    g.pose().pushMatrix();
                    g.pose().scale(1f / k, 1f / k);
                    g.blit(i.tex.id(), Math.round(i.x0 * k), Math.round(i.y0 * k),
                            Math.round(i.x1 * k), Math.round(i.y1 * k),
                            i.u0, i.u1, i.tex.v(i.v0), i.tex.v(i.v1));
                    g.pose().popMatrix();
                }
                g.nextStratum();
            }
            for (Text t : texts) {
                g.pose().pushMatrix();
                g.pose().translate(t.x, t.y);
                g.pose().scale(t.scale, t.scale);
                int dx = t.centered ? Math.round(-font.width(t.text) / 2f) : 0;
                g.text(font, t.text, dx, 0, t.color, false);
                g.pose().popMatrix();
            }
        }

        void flush(PoseStack pose, SubmitNodeCollector collector) {
            List<Float> layers = new ArrayList<>();
            for (Rect r : rects) if (!layers.contains(r.layer)) layers.add(r.layer);
            for (Image i : images) if (!layers.contains(i.layer)) layers.add(i.layer);
            layers.sort(Float::compare);

            int orderIdx = 0;
            for (float layer : layers) {
                float z = layer * 0.3f;
                List<Rect> layerRects = new ArrayList<>();
                for (Rect r : rects) if (r.layer == layer) layerRects.add(r);
                if (!layerRects.isEmpty()) {
                    collector.order(orderIdx++).submitCustomGeometry(pose, RenderTypes.text(whiteTex()), (entry, vc) -> {
                        Matrix4f m = entry.pose();
                        for (Rect r : layerRects) {
                            vc.addVertex(m, r.x0, r.y0, z).setColor(r.top).setUv(0.5f, 0.5f).setLight(FULL);
                            vc.addVertex(m, r.x0, r.y1, z).setColor(r.bottom).setUv(0.5f, 0.5f).setLight(FULL);
                            vc.addVertex(m, r.x1, r.y1, z).setColor(r.bottom).setUv(0.5f, 0.5f).setLight(FULL);
                            vc.addVertex(m, r.x1, r.y0, z).setColor(r.top).setUv(0.5f, 0.5f).setLight(FULL);
                        }
                    });
                }
                for (Image i : images) {
                    if (i.layer != layer) continue;
                    collector.order(orderIdx++).submitCustomGeometry(pose, RenderTypes.text(i.tex.id()), (entry, vc) -> {
                        Matrix4f m = entry.pose();
                        float v0 = i.tex.v(i.v0), v1 = i.tex.v(i.v1);
                        vc.addVertex(m, i.x0, i.y0, z).setColor(WHITE).setUv(i.u0, v0).setLight(FULL);
                        vc.addVertex(m, i.x0, i.y1, z).setColor(WHITE).setUv(i.u0, v1).setLight(FULL);
                        vc.addVertex(m, i.x1, i.y1, z).setColor(WHITE).setUv(i.u1, v1).setLight(FULL);
                        vc.addVertex(m, i.x1, i.y0, z).setColor(WHITE).setUv(i.u1, v0).setLight(FULL);
                    });
                }
            }
            OrderedSubmitNodeCollector textOrder = collector.order(orderIdx);
            for (Text t : texts) {
                pose.pushPose();
                pose.translate(t.x, t.y, 3f);
                pose.scale(t.scale, t.scale, 1f);
                float dx = t.centered ? -font.width(t.text) / 2f : 0f;
                textOrder.submitText(pose, dx, 0f, Component.literal(t.text).getVisualOrderText(),
                        false, Font.DisplayMode.NORMAL, FULL, t.color, 0, 0);
                pose.popPose();
            }
        }
*///?} else {
        void flush(PoseStack pose, MultiBufferSource buffers) {
            Matrix4f m = pose.last().pose();
            // Ebenen nacheinander: so stimmt die Ueberdeckung auch bei durchsichtigen Flaechen
            List<Float> layers = new ArrayList<>();
            for (Rect r : rects) if (!layers.contains(r.layer)) layers.add(r.layer);
            for (Image i : images) if (!layers.contains(i.layer)) layers.add(i.layer);
            layers.sort(Float::compare);

            for (float layer : layers) {
                float z = layer * 0.3f;
                VertexConsumer vc = null;
                for (Rect r : rects) {
                    if (r.layer != layer) continue;
                    if (vc == null) vc = buffers.getBuffer(RenderType.textBackground());
                    vc.addVertex(m, r.x0, r.y0, z).setColor(r.top).setLight(FULL);
                    vc.addVertex(m, r.x0, r.y1, z).setColor(r.bottom).setLight(FULL);
                    vc.addVertex(m, r.x1, r.y1, z).setColor(r.bottom).setLight(FULL);
                    vc.addVertex(m, r.x1, r.y0, z).setColor(r.top).setLight(FULL);
                }
                for (Image i : images) {
                    if (i.layer != layer) continue;
                    VertexConsumer ic = buffers.getBuffer(RenderType.text(i.tex.id()));
                    float u0 = i.u0, u1 = i.u1;
                    float v0 = i.tex.v(i.v0), v1 = i.tex.v(i.v1);
                    ic.addVertex(m, i.x0, i.y0, z).setColor(WHITE).setUv(u0, v0).setLight(FULL);
                    ic.addVertex(m, i.x0, i.y1, z).setColor(WHITE).setUv(u0, v1).setLight(FULL);
                    ic.addVertex(m, i.x1, i.y1, z).setColor(WHITE).setUv(u1, v1).setLight(FULL);
                    ic.addVertex(m, i.x1, i.y0, z).setColor(WHITE).setUv(u1, v0).setLight(FULL);
                    vc = null; // Puffer wurde gewechselt
                }
                if (buffers instanceof MultiBufferSource.BufferSource bs) {
                    bs.endBatch(RenderType.textBackground());
                    for (Image i : images) if (i.layer == layer) bs.endBatch(RenderType.text(i.tex.id()));
                }
            }
            for (Text t : texts) {
                pose.pushPose();
                pose.translate(t.x, t.y, 3f);
                pose.scale(t.scale, t.scale, 1f);
                float dx = t.centered ? -font.width(t.text) / 2f : 0f;
                font.drawInBatch(t.text, dx, 0, t.color, false, pose.last().pose(), buffers,
                        Font.DisplayMode.NORMAL, 0, FULL);
                pose.popPose();
            }
        }
//?}
    }
}
