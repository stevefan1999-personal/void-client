package jagtheora.vorbis;

import com.jcraft.jorbis.Comment;
import com.jcraft.jorbis.Info;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;
import jagtheora.ogg.OggPacket;

public class VorbisInfo extends SimplePeer {
    // Public fields read by Class348_Sub23_Sub1 (audio decoder); kept in sync with the
    // backing JOrbis Info object after every header packet.
    public int rate;
    public int channels;

    private static final void initFields() {
        // Native side cached JNI field IDs; pure Java has direct field access.
    }

    public VorbisInfo() {
        this.init();
        if (this.b()) {
            throw new IllegalStateException();
        }
    }

    private final void init() {
        Info info = new Info();
        info.init();
        JagtheoraPeers.bind(this, info);
    }

    public final int headerIn(VorbisComment commentWrapper, OggPacket packetWrapper) {
        Info info = JagtheoraPeers.get(this);
        Comment comment = JagtheoraPeers.get(commentWrapper);
        com.jcraft.jogg.Packet packet = JagtheoraPeers.get(packetWrapper);
        if (info == null || comment == null || packet == null) return -1;
        int rc = info.synthesis_headerin(comment, packet);
        // Mirror the parsed header into the public fields the obfuscated client reads.
        this.rate = info.rate;
        this.channels = info.channels;
        return rc;
    }

    protected final void clear() {
        Info info = JagtheoraPeers.get(this);
        if (info != null) info.clear();
        JagtheoraPeers.clear(this);
    }

    static {
        VorbisInfo.initFields();
    }
}
