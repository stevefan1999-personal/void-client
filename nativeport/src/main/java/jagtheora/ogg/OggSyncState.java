package jagtheora.ogg;

import com.jcraft.jogg.SyncState;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;

public class OggSyncState extends SimplePeer {
    public OggSyncState() {
        this.init();
        if (this.b()) {
            throw new IllegalStateException();
        }
    }

    public final boolean reset() {
        SyncState s = JagtheoraPeers.get(this);
        if (s == null) return false;
        return s.reset() == 0;
    }

    private final void init() {
        SyncState s = new SyncState();
        s.init();
        JagtheoraPeers.bind(this, s);
    }

    protected final void clear() {
        SyncState s = JagtheoraPeers.get(this);
        if (s != null) s.clear();
        JagtheoraPeers.clear(this);
    }

    public final boolean write(byte[] data, int len) {
        SyncState s = JagtheoraPeers.get(this);
        if (s == null) return false;
        int offset = s.buffer(len);
        if (offset < 0) return false;
        System.arraycopy(data, 0, s.data, offset, len);
        return s.wrote(len) == 0;
    }

    public final int pageOut(OggPage page) {
        SyncState s = JagtheoraPeers.get(this);
        if (s == null) return -1;
        com.jcraft.jogg.Page jorbisPage = JagtheoraPeers.get(page);
        if (jorbisPage == null) {
            jorbisPage = new com.jcraft.jogg.Page();
            JagtheoraPeers.bind(page, jorbisPage);
        }
        return s.pageout(jorbisPage);
    }

    public final long pageSeek(OggPage page) {
        SyncState s = JagtheoraPeers.get(this);
        if (s == null) return -1L;
        com.jcraft.jogg.Page jorbisPage = JagtheoraPeers.get(page);
        if (jorbisPage == null) {
            jorbisPage = new com.jcraft.jogg.Page();
            JagtheoraPeers.bind(page, jorbisPage);
        }
        return s.pageseek(jorbisPage);
    }
}
