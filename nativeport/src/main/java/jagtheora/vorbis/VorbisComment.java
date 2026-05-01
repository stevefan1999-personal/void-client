package jagtheora.vorbis;

import com.jcraft.jorbis.Comment;
import jagtheora.misc.JagtheoraPeers;
import jagtheora.misc.SimplePeer;

public class VorbisComment extends SimplePeer {
    public VorbisComment() {
        this.init();
        if (this.b()) {
            throw new IllegalStateException();
        }
    }

    protected final void clear() {
        Comment c = JagtheoraPeers.get(this);
        com.jcraft.jorbis.JorbisBridge.clear(c);
        JagtheoraPeers.clear(this);
    }

    private final void init() {
        Comment c = new Comment();
        c.init();
        JagtheoraPeers.bind(this, c);
    }
}
