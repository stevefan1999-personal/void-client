package com.jcraft.jorbis;

// Bridge to package-private members of JOrbis's Comment / DspState that we need to
// drive the jagtheora.* adapters. Lives in com.jcraft.jorbis so it can see them.
public final class JorbisBridge {
    private JorbisBridge() {}

    public static void clear(Comment c) {
        if (c != null) c.clear();
    }

    public static double granuleTime(DspState dsp) {
        if (dsp == null || dsp.vi == null || dsp.vi.rate == 0) return 0.0;
        return ((double) dsp.granulepos) / (double) dsp.vi.rate;
    }
}
