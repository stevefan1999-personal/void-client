package jagtheora.ogg;

import com.jcraft.jogg.Packet;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;

public class OggPacket extends SimplePeer {
    public OggPacket() {
        JagtheoraPeers.bind(this, new Packet());
    }

    private Packet packet() {
        Packet p = JagtheoraPeers.get(this);
        if (p == null) {
            p = new Packet();
            JagtheoraPeers.bind(this, p);
        }
        return p;
    }

    public final boolean isTheora() {
        // First Theora packet starts with 0x80 'theora' — sniff bytes when present.
        Packet p = packet();
        if (p.packet_base == null || p.bytes < 7) return false;
        if ((p.packet_base[p.packet] & 0xFF) != 0x80) return false;
        return p.packet_base[p.packet + 1] == 't'
                && p.packet_base[p.packet + 2] == 'h'
                && p.packet_base[p.packet + 3] == 'e'
                && p.packet_base[p.packet + 4] == 'o'
                && p.packet_base[p.packet + 5] == 'r'
                && p.packet_base[p.packet + 6] == 'a';
    }

    protected final void clear() {
        JagtheoraPeers.clear(this);
    }

    public final byte[] getData() {
        Packet p = packet();
        if (p.packet_base == null) return new byte[0];
        byte[] out = new byte[p.bytes];
        System.arraycopy(p.packet_base, p.packet, out, 0, p.bytes);
        return out;
    }

    public final int isHeader() {
        Packet p = packet();
        if (p.packet_base == null || p.bytes < 1) return 0;
        return (p.packet_base[p.packet] & 0x80) != 0 ? 1 : 0;
    }

    public final int isKeyFrame() {
        Packet p = packet();
        if (p.packet_base == null || p.bytes < 1) return 0;
        return ((p.packet_base[p.packet] >> 6) & 1) == 0 ? 1 : 0;
    }

    public final boolean isVorbis() {
        Packet p = packet();
        if (p.packet_base == null || p.bytes < 7) return false;
        return p.packet_base[p.packet + 1] == 'v'
                && p.packet_base[p.packet + 2] == 'o'
                && p.packet_base[p.packet + 3] == 'r'
                && p.packet_base[p.packet + 4] == 'b'
                && p.packet_base[p.packet + 5] == 'i'
                && p.packet_base[p.packet + 6] == 's';
    }
}
