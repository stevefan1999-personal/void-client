package com.jcraft.jogg;

// Lives in package com.jcraft.jogg so it can read package-private accessors on Page
// (version/continued/pageno) and StreamState that the JOrbis 0.0.17 API does not
// expose publicly.
public final class JoggBridge {
    private JoggBridge() {}

    public static int version(Page p) { return p.version(); }
    public static int continued(Page p) { return p.continued(); }
    public static int pageno(Page p) { return p.pageno(); }

    public static int packets(Page p) {
        // Reproduce libogg's ogg_page_packets: count of fully-completed packets in
        // the page = number of lacing values strictly less than 255.
        if (p.header_base == null || p.header_len < 27) return 0;
        int n = p.header_base[p.header + 26] & 0xFF;
        int completed = 0;
        for (int i = 0; i < n; i++) {
            if ((p.header_base[p.header + 27 + i] & 0xFF) < 255) {
                completed++;
            }
        }
        return completed;
    }
}
