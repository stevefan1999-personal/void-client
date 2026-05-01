/*
 * Decompiled with CFR 0.152.
 */
package jagtheora.theora;

import jagtheora.misc.SimplePeer;
import jagtheora.ogg.OggPacket;
import jagtheora.theora.Frame;
import jagtheora.theora.GranulePos;
import jagtheora.theora.SetupInfo;
import jagtheora.theora.TheoraInfo;

public class DecoderContext
extends SimplePeer {
    public final long granuleFrame(GranulePos var1) {
        return 0;
    }

    protected final void clear() {

    }

    public final int setPostProcessingLevel(int var1) {

        return 0;

    }

    public final int decodePacketIn(OggPacket var1, GranulePos var2) {

        return 0;

    }

    public final int getMaxPostProcessingLevel() {

        return 0;

    }

    public final double granuleTime(GranulePos var1) {

        return 0.0;

    }

    public final int setGranulePosition(long var1) {

        return 0;

    }

    public DecoderContext(TheoraInfo theoraInfo, SetupInfo setupInfo) {
        this.init(theoraInfo, setupInfo);
        if (this.b()) {
            throw new IllegalArgumentException("");
        }
    }

    private final void init(TheoraInfo var1, SetupInfo var2) {

    }

    public final int decodeFrame(Frame var1) {

        return 0;

    }
}

