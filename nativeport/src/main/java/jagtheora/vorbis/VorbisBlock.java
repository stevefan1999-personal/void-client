package jagtheora.vorbis;

import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.DspState;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;
import jagtheora.ogg.OggPacket;

public class VorbisBlock extends SimplePeer {
    public VorbisBlock(DSPState dspState) {
        this.init(dspState);
        if (this.b()) {
            throw new IllegalStateException();
        }
    }

    protected final void clear() {
        Block block = JagtheoraPeers.get(this);
        if (block != null) block.clear();
        JagtheoraPeers.clear(this);
    }

    private final void init(DSPState dspWrapper) {
        DspState dsp = JagtheoraPeers.get(dspWrapper);
        if (dsp == null) return;
        Block block = new Block(dsp);
        block.init(dsp);
        JagtheoraPeers.bind(this, block);
    }

    public final int synthesis(OggPacket packetWrapper) {
        Block block = JagtheoraPeers.get(this);
        com.jcraft.jogg.Packet packet = JagtheoraPeers.get(packetWrapper);
        if (block == null || packet == null) return -1;
        return block.synthesis(packet);
    }
}
