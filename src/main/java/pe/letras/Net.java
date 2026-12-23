package pe.letras;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Parte común (cliente y servidor). El servidor solo reenvía "qué está sonando";
 * nunca reenvía audio: cada jugador descarga la canción en su propia PC.
 */
public class Net implements ModInitializer {
    /** source: "yt", "au" (Audius), "local" o "" (nada sonando). */
    public record Song(String source, String id, String title, String artist, String lyric,
                       int seconds, long position, long offset, boolean paused) {
        static void write(RegistryFriendlyByteBuf b, Song s) {
            b.writeUtf(cut(s.source, 8), 8);
            b.writeUtf(cut(s.id, 32), 32);
            b.writeUtf(cut(s.title, 120), 120);
            b.writeUtf(cut(s.artist, 80), 80);
            b.writeUtf(cut(s.lyric, 100), 100);
            b.writeVarInt(s.seconds);
            b.writeVarLong(s.position);
            b.writeLong(s.offset);
            b.writeBoolean(s.paused);
        }

        static Song read(RegistryFriendlyByteBuf b) {
            return new Song(b.readUtf(8), b.readUtf(32), b.readUtf(120), b.readUtf(80), b.readUtf(100),
                    b.readVarInt(), b.readVarLong(), b.readLong(), b.readBoolean());
        }
    }

    static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }

    /** Jugador -> servidor. */
    public record Share(Song song) implements CustomPacketPayload {
        public static final Type<Share> TYPE = new Type<>(Identifier.fromNamespaceAndPath("letras", "share"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Share> CODEC =
                StreamCodec.of((b, p) -> Song.write(b, p.song), b -> new Share(Song.read(b)));
        @Override public Type<Share> type() { return TYPE; }
    }

    /** Servidor -> demás jugadores. */
    public record Peer(UUID player, Song song) implements CustomPacketPayload {
        public static final Type<Peer> TYPE = new Type<>(Identifier.fromNamespaceAndPath("letras", "peer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Peer> CODEC = StreamCodec.of(
                (b, p) -> { b.writeUUID(p.player); Song.write(b, p.song); },
                b -> new Peer(b.readUUID(), Song.read(b)));
        @Override public Type<Peer> type() { return TYPE; }
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(Share.TYPE, Share.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Peer.TYPE, Peer.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Share.TYPE, (payload, context) ->
                relay(context.server(), context.player(), payload.song()));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) ->
                relay(server, listener.player, new Song("", "", "", "", "", 0, 0, 0, false)));
    }

    private static void relay(net.minecraft.server.MinecraftServer server, ServerPlayer from, Song song) {
        Peer peer = new Peer(from.getUUID(), song);
        for (ServerPlayer other : PlayerLookup.all(server))
            if (other != from && ServerPlayNetworking.canSend(other, Peer.TYPE.id()))
                ServerPlayNetworking.send(other, peer);
    }
}
