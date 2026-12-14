package dev.mchandy.net;

import dev.mchandy.MCHandy;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Netzwerk-Nachrichten von Blockfeed (Fotos posten, Herzen, Kommentare). Eigene Datei, damit
 * {@link Payloads} und {@link ModNetwork} fast unveraendert bleiben.
 *
 * <p>Zeiten sind Minecraft-Tageszeit mit Tagen ({@code getDayTime()}), wie ueberall auf dem Handy.
 */
public final class FeedPayloads {
    private FeedPayloads() {}

    /** So viele Beitraege behaelt der Server insgesamt, der aelteste faellt raus. */
    public static final int MAX_POSTS = 200;
    public static final int MAX_COMMENTS = 100;
    public static final int MAX_CAPTION = 120;
    public static final int MAX_COMMENT = 120;
    /** Grosses Bild und Vorschau zusammen. */
    public static final int MAX_BYTES = 300_000;
    public static final int MAX_THUMB_BYTES = 40_000;
    public static final int CHUNK = 28_000;
    public static final int MAX_CHUNKS = (MAX_BYTES + CHUNK - 1) / CHUNK;

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, path);
    }

    /** Meldet alles an. Wird einmal aus {@link ModNetwork} aufgerufen. */
    static void register(PayloadRegistrar r) {
        r.playToServer(Ask.TYPE, Ask.CODEC, (p, ctx) -> dev.mchandy.server.FeedManager.onAsk((ServerPlayer) ctx.player()));
        r.playToServer(AskPhoto.TYPE, AskPhoto.CODEC, (p, ctx) -> dev.mchandy.server.FeedManager.onAskPhoto((ServerPlayer) ctx.player(), p));
        r.playToServer(AskComments.TYPE, AskComments.CODEC, (p, ctx) -> dev.mchandy.server.FeedManager.onAskComments((ServerPlayer) ctx.player(), p));
        r.playToServer(Upload.TYPE, Upload.CODEC, (p, ctx) -> dev.mchandy.server.FeedManager.onUpload((ServerPlayer) ctx.player(), p));
        r.playToServer(Like.TYPE, Like.CODEC, (p, ctx) -> dev.mchandy.server.FeedManager.onLike((ServerPlayer) ctx.player(), p));
        r.playToServer(Write.TYPE, Write.CODEC, (p, ctx) -> dev.mchandy.server.FeedManager.onWrite((ServerPlayer) ctx.player(), p));
        r.playToServer(Delete.TYPE, Delete.CODEC, (p, ctx) -> dev.mchandy.server.FeedManager.onDelete((ServerPlayer) ctx.player(), p));
        r.playToClient(Posts.TYPE, Posts.CODEC, (p, ctx) -> dev.mchandy.client.feed.FeedClient.onPosts(p));
        r.playToClient(Changed.TYPE, Changed.CODEC, (p, ctx) -> dev.mchandy.client.feed.FeedClient.onChanged(p));
        r.playToClient(Photo.TYPE, Photo.CODEC, (p, ctx) -> dev.mchandy.client.feed.FeedClient.onPhoto(p));
        r.playToClient(Comments.TYPE, Comments.CODEC, (p, ctx) -> dev.mchandy.client.feed.FeedClient.onComments(p));
        r.playToClient(Uploaded.TYPE, Uploaded.CODEC, (p, ctx) -> dev.mchandy.client.feed.FeedClient.onUploaded(p));
        r.playToClient(News.TYPE, News.CODEC, (p, ctx) -> dev.mchandy.client.feed.FeedClient.onNews(p));
    }

    private static <T> void writeList(FriendlyByteBuf buf, List<T> list, int max, BiConsumer<FriendlyByteBuf, T> writer) {
        int n = Math.min(max, list.size());
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) writer.accept(buf, list.get(i));
    }

    private static <T> List<T> readList(FriendlyByteBuf buf, int max, Function<FriendlyByteBuf, T> reader) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new io.netty.handler.codec.DecoderException("MC-Handy: zu viele Eintraege: " + n);
        List<T> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(reader.apply(buf));
        return list;
    }

    // ------------------------------------------------------------ Bausteine

    /** Ein Beitrag aus Sicht des Empfaengers. liked = ich habe ein Herz gegeben, mayDelete = ich darf ihn loeschen. */
    public record Post(int id, UUID author, String name, String caption, long time, int likes, int comments,
                       boolean liked, boolean mayDelete) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeUUID(author);
            buf.writeUtf(Payloads.cut(name, 32), 32);
            buf.writeUtf(Payloads.cut(caption, MAX_CAPTION), MAX_CAPTION);
            buf.writeVarLong(Math.max(0, time));
            buf.writeVarInt(likes);
            buf.writeVarInt(comments);
            buf.writeBoolean(liked);
            buf.writeBoolean(mayDelete);
        }

        static Post read(FriendlyByteBuf buf) {
            return new Post(buf.readVarInt(), buf.readUUID(), buf.readUtf(32), buf.readUtf(MAX_CAPTION), buf.readVarLong(),
                    buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
        }
    }

    public record Comment(int id, UUID author, String name, String text, long time, boolean mayDelete) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeUUID(author);
            buf.writeUtf(Payloads.cut(name, 32), 32);
            buf.writeUtf(Payloads.cut(text, MAX_COMMENT), MAX_COMMENT);
            buf.writeVarLong(Math.max(0, time));
            buf.writeBoolean(mayDelete);
        }

        static Comment read(FriendlyByteBuf buf) {
            return new Comment(buf.readVarInt(), buf.readUUID(), buf.readUtf(32), buf.readUtf(MAX_COMMENT),
                    buf.readVarLong(), buf.readBoolean());
        }
    }

    // ------------------------------------------------------------ Client -> Server

    /** Bitte um alle Beitraege (ohne Bilder). */
    public record Ask() implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(id("feed_ask"));
        public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Bitte um ein Bild, small = Vorschau. */
    public record AskPhoto(int post, boolean small) implements CustomPacketPayload {
        public static final Type<AskPhoto> TYPE = new Type<>(id("feed_ask_photo"));
        public static final StreamCodec<FriendlyByteBuf, AskPhoto> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.post); buf.writeBoolean(p.small); },
                buf -> new AskPhoto(buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record AskComments(int post) implements CustomPacketPayload {
        public static final Type<AskComments> TYPE = new Type<>(id("feed_ask_comments"));
        public static final StreamCodec<FriendlyByteBuf, AskComments> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeVarInt(p.post), buf -> new AskComments(buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Teil eines neuen Beitrags. Die Daten sind erst die Vorschau (thumbBytes lang), dann das grosse Bild, beides JPEG. */
    public record Upload(int transfer, int index, int total, int thumbBytes, String caption, byte[] data) implements CustomPacketPayload {
        public static final Type<Upload> TYPE = new Type<>(id("feed_upload"));
        public static final StreamCodec<FriendlyByteBuf, Upload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.transfer);
                    buf.writeVarInt(p.index);
                    buf.writeVarInt(p.total);
                    buf.writeVarInt(p.thumbBytes);
                    buf.writeUtf(Payloads.cut(p.caption, MAX_CAPTION), MAX_CAPTION);
                    buf.writeByteArray(p.data);
                },
                buf -> new Upload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readUtf(MAX_CAPTION), buf.readByteArray(CHUNK)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Like(int post, boolean on) implements CustomPacketPayload {
        public static final Type<Like> TYPE = new Type<>(id("feed_like"));
        public static final StreamCodec<FriendlyByteBuf, Like> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.post); buf.writeBoolean(p.on); },
                buf -> new Like(buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Kommentar schreiben. */
    public record Write(int post, String text) implements CustomPacketPayload {
        public static final Type<Write> TYPE = new Type<>(id("feed_write"));
        public static final StreamCodec<FriendlyByteBuf, Write> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.post); buf.writeUtf(Payloads.cut(p.text, MAX_COMMENT), MAX_COMMENT); },
                buf -> new Write(buf.readVarInt(), buf.readUtf(MAX_COMMENT)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Beitrag (comment = 0) oder einen Kommentar loeschen. */
    public record Delete(int post, int comment) implements CustomPacketPayload {
        public static final Type<Delete> TYPE = new Type<>(id("feed_delete"));
        public static final StreamCodec<FriendlyByteBuf, Delete> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.post); buf.writeVarInt(p.comment); },
                buf -> new Delete(buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    // ------------------------------------------------------------ Server -> Client

    /** Alle Beitraege, neueste zuerst. enabled = false: der Server hat Blockfeed abgeschaltet. */
    public record Posts(boolean enabled, List<Post> posts) implements CustomPacketPayload {
        public static final Type<Posts> TYPE = new Type<>(id("feed_posts"));
        public static final StreamCodec<FriendlyByteBuf, Posts> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeBoolean(p.enabled); writeList(buf, p.posts, MAX_POSTS, (b, x) -> x.write(b)); },
                buf -> new Posts(buf.readBoolean(), readList(buf, MAX_POSTS, Post::read)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Neuer Stand eines Beitrags, gone = es gibt ihn nicht mehr (dann zaehlt nur die ID). */
    public record Changed(Post post, boolean gone) implements CustomPacketPayload {
        public static final Type<Changed> TYPE = new Type<>(id("feed_changed"));
        public static final StreamCodec<FriendlyByteBuf, Changed> CODEC = StreamCodec.of(
                (buf, p) -> { p.post.write(buf); buf.writeBoolean(p.gone); },
                buf -> new Changed(Post.read(buf), buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Photo(int post, boolean small, byte[] jpeg) implements CustomPacketPayload {
        public static final Type<Photo> TYPE = new Type<>(id("feed_photo"));
        public static final StreamCodec<FriendlyByteBuf, Photo> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.post); buf.writeBoolean(p.small); buf.writeByteArray(p.jpeg); },
                buf -> new Photo(buf.readVarInt(), buf.readBoolean(), buf.readByteArray(MAX_BYTES)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Alle Kommentare eines Beitrags, aelteste zuerst. */
    public record Comments(int post, List<Comment> list) implements CustomPacketPayload {
        public static final Type<Comments> TYPE = new Type<>(id("feed_comments"));
        public static final StreamCodec<FriendlyByteBuf, Comments> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.post); writeList(buf, p.list, MAX_COMMENTS, (b, x) -> x.write(b)); },
                buf -> new Comments(buf.readVarInt(), readList(buf, MAX_COMMENTS, Comment::read)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Antwort auf einen neuen Beitrag: OK oder warum es nicht ging. */
    public record Uploaded(byte result) implements CustomPacketPayload {
        public static final byte OK = 0, FAILED = 1, TOO_FAST = 2;
        public static final Type<Uploaded> TYPE = new Type<>(id("feed_uploaded"));
        public static final StreamCodec<FriendlyByteBuf, Uploaded> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByte(p.result), buf -> new Uploaded(buf.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Mitteilung fuer den Autor: jemand hat ein Herz gegeben (text leer) oder kommentiert. */
    public record News(String name, String text) implements CustomPacketPayload {
        public static final Type<News> TYPE = new Type<>(id("feed_news"));
        public static final StreamCodec<FriendlyByteBuf, News> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUtf(Payloads.cut(p.name, 32), 32); buf.writeUtf(Payloads.cut(p.text, MAX_COMMENT), MAX_COMMENT); },
                buf -> new News(buf.readUtf(32), buf.readUtf(MAX_COMMENT)));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
