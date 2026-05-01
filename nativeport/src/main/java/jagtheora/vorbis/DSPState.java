package jagtheora.vorbis;

import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.DspState;
import com.jcraft.jorbis.Info;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;

public class DSPState extends SimplePeer {
    public DSPState(VorbisInfo info) {
        this.init(info);
        if (this.b()) {
            throw new IllegalStateException();
        }
    }

    private final void init(VorbisInfo infoWrapper) {
        Info info = JagtheoraPeers.get(infoWrapper);
        if (info == null) return;
        DspState dsp = new DspState();
        if (dsp.synthesis_init(info) != 0) return;
        JagtheoraPeers.bind(this, dsp);
    }

    public final float[][] pcmOut(int n) {
        DspState dsp = JagtheoraPeers.get(this);
        if (dsp == null) return null;
        float[][][] pcm = new float[1][][];
        int samples = dsp.synthesis_pcmout(pcm, new int[1]);
        if (samples <= 0) return null;
        return pcm[0];
    }

    public final void read(int n) {
        DspState dsp = JagtheoraPeers.get(this);
        if (dsp != null) dsp.synthesis_read(n);
    }

    public final void blockIn(VorbisBlock blockWrapper) {
        DspState dsp = JagtheoraPeers.get(this);
        Block block = JagtheoraPeers.get(blockWrapper);
        if (dsp != null && block != null) dsp.synthesis_blockin(block);
    }

    protected final void clear() {
        DspState dsp = JagtheoraPeers.get(this);
        if (dsp != null) dsp.clear();
        JagtheoraPeers.clear(this);
    }

    public final double granuleTime() {
        DspState dsp = JagtheoraPeers.get(this);
        return com.jcraft.jorbis.JorbisBridge.granuleTime(dsp);
    }
}
