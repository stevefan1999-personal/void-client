package jagtheora.ogg;

import com.jcraft.jogg.Page;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;

public class OggPage extends SimplePeer {
    public OggPage() {
        JagtheoraPeers.bind(this, new Page());
    }

    private Page page() {
        Page p = JagtheoraPeers.get(this);
        if (p == null) {
            p = new Page();
            JagtheoraPeers.bind(this, p);
        }
        return p;
    }

    public final int getVersion() {
        return com.jcraft.jogg.JoggBridge.version(page());
    }

    public final boolean isContinued() {
        return com.jcraft.jogg.JoggBridge.continued(page()) != 0;
    }

    public final int getSerialNumber() {
        return page().serialno();
    }

    public final boolean isEOS() {
        return page().eos() != 0;
    }

    public final long getGranulePos() {
        return page().granulepos();
    }

    public final boolean isBOS() {
        return page().bos() != 0;
    }

    protected final void clear() {
        JagtheoraPeers.clear(this);
    }

    public final long getPageNumber() {
        return com.jcraft.jogg.JoggBridge.pageno(page());
    }

    public final int getCompletedPackets() {
        return com.jcraft.jogg.JoggBridge.packets(page());
    }
}
