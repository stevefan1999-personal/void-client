package jagtheora.ogg;

import com.jcraft.jogg.Packet;
import com.jcraft.jogg.StreamState;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;

public class OggStreamState extends SimplePeer {
    public OggStreamState(int serialNo) {
        if (!this.init(serialNo)) {
            throw new IllegalStateException();
        }
    }

    public final int packetPeek(OggPacket packet) {
        // JOrbis 0.0.17 lacks packetpeek; fall back to packetout. Callers that
        // wanted only a peek will need to re-feed the page on miss.
        return packetOut(packet);
    }

    public final int packetPeek() {
        return packetOut();
    }

    private final boolean init(int serialNo) {
        StreamState s = new StreamState();
        s.init(serialNo);
        JagtheoraPeers.bind(this, s);
        return true;
    }

    public final boolean isEOS() {
        StreamState s = JagtheoraPeers.get(this);
        return s != null && s.e_o_s != 0;
    }

    protected final void clear() {
        StreamState s = JagtheoraPeers.get(this);
        if (s != null) s.clear();
        JagtheoraPeers.clear(this);
    }

    public final boolean pageIn(OggPage page) {
        StreamState s = JagtheoraPeers.get(this);
        if (s == null) return false;
        com.jcraft.jogg.Page p = JagtheoraPeers.get(page);
        if (p == null) return false;
        return s.pagein(p) == 0;
    }

    public final boolean reset() {
        StreamState s = JagtheoraPeers.get(this);
        return s != null && s.reset() == 0;
    }

    public final int packetOut() {
        StreamState s = JagtheoraPeers.get(this);
        if (s == null) return -1;
        return s.packetout(null);
    }

    public final int packetOut(OggPacket packet) {
        StreamState s = JagtheoraPeers.get(this);
        if (s == null) return -1;
        Packet p = JagtheoraPeers.get(packet);
        if (p == null) {
            p = new Packet();
            JagtheoraPeers.bind(packet, p);
        }
        return s.packetout(p);
    }

    public final boolean resetSerialNo(int serialNo) {
        StreamState s = JagtheoraPeers.get(this);
        if (s == null) return false;
        s.reset();
        s.init(serialNo);
        return true;
    }
}
