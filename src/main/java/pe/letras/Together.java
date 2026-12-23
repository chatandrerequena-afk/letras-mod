package pe.letras;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Lado cliente: comparte tu música, recuerda la de los demás y permite escucharla juntos. */
public final class Together {
    public record Heard(Net.Song song, long received) {
        /** Posición estimada ahora mismo. */
        long position() {
            return song.position() + (song.paused() ? 0 : (System.nanoTime() - received) / 1_000_000);
        }
    }

    static final Map<UUID, Heard> peers = new ConcurrentHashMap<>();
    static UUID following;
    private static String followedId = "";
    private static int ticks;
    private static String lastKey = "";

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Net.Peer.TYPE, (payload, context) ->
                context.client().execute(() -> receive(payload.player(), payload.song())));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
            peers.clear();
            following = null;
            lastKey = "";
        }));
    }

    private static void receive(UUID id, Net.Song song) {
        if (song.source().isEmpty()) peers.remove(id);
        else peers.put(id, new Heard(song, System.nanoTime()));
        if (id.equals(following)) sync();
    }

    static void follow(UUID id) {
        following = id;
        followedId = "";
        sync();
    }

    static void unfollow() {
        following = null;
        followedId = "";
    }

    private static void sync() {
        UUID leader = following;
        if (leader == null) return;
        Heard h = peers.get(leader);
        if (h == null) {
            unfollow();
            Music.stopPlayback();
            return;
        }
        Net.Song s = h.song();
        String key = s.source() + ":" + s.id();
        if (!key.equals(followedId)) {
            followedId = key;
            Music.Track track = trackOf(s);
            if (track == null) {
                Music.stopPlayback();
                Music.status = "Usa un archivo propio: no se puede compartir";
                return;
            }
            Music.playFollowing(track, () -> {
                Heard now = peers.get(leader);
                return now == null ? 0 : now.position();
            });
        }
        Music.setPaused(s.paused());
        Music.offset = s.offset();
    }

    /** Las direcciones se arman aquí: nunca se abre un link que mande otro jugador. */
    private static Music.Track trackOf(Net.Song s) {
        if (s.source().equals("yt") && s.id().matches("[A-Za-z0-9_-]{11}"))
            return new Music.Track(s.title(), s.artist(), s.seconds(), null, null, s.id());
        if (s.source().equals("au") && s.id().matches("[A-Za-z0-9]{1,24}"))
            return new Music.Track(s.title(), s.artist(), s.seconds(), Music.audiusUrl(s.id()), null, null);
        return null;
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || !ClientPlayNetworking.canSend(Net.Share.TYPE)) return;
        Net.Song song = mine();
        String key = song.source() + song.id() + song.paused() + song.offset() + song.lyric();
        ticks++;
        // al instante si cambia algo (máx. 4 por segundo); si no, cada 2 segundos
        boolean changed = !key.equals(lastKey) && ticks >= 5;
        if (!changed && (ticks < 40 || song.source().isEmpty())) return;
        ticks = 0;
        lastKey = key;
        ClientPlayNetworking.send(new Net.Share(song));
    }

    private static Net.Song mine() {
        Music.Track t = Music.current;
        if (t == null || !Settings.share)
            return new Net.Song("", "", "", "", "", 0, 0, 0, false);
        String source = "local", id = "";
        if (t.youtube() != null) { source = "yt"; id = t.youtube(); }
        else if (t.url() != null) { source = "au"; id = t.url().replaceAll(".*/tracks/([^/]+)/stream.*", "$1"); }
        int i = Music.currentLine();
        String lyric = i < 0 || i >= Music.lines.size() ? "" : Music.lines.get(i).text();
        return new Net.Song(source, id, t.title(), t.artist(), lyric, t.seconds(),
                Music.position(), Music.offset, !Music.sounding()); // cargando cuenta como pausa
    }
}
