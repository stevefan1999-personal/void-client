/*
 * Decompiled with CFR 0.152.
 */
package netscape.security;

import java.net.URL;

public final class Principal {
    public static final int CODEBASE_EXACT = 1;
    public static final int CODEBASE_REGEXP = 2;
    public static final int CERT = 3;
    public static final int CERT_FINGERPRINT = 4;
    public static final int CERT_KEY = 5;
    private int type = 3;
    private URL url = null;

    public Principal() {
    }

    public Principal(URL uRL) {
        this.url = uRL;
    }

    public Principal(int n, String string) {
        this.type = n;
    }

    public Principal(int n, byte[] byArray) {
        this.type = n;
    }

    public Principal(int n, byte[] byArray, Class clazz) {
        this.type = n;
    }

    public boolean isCodebase() {
        return this.isCodebaseExact() || this.isCodebaseRegexp();
    }

    public boolean isCodebaseExact() {
        return this.type == 1;
    }

    public boolean isCodebaseRegexp() {
        return this.type == 2;
    }

    public boolean isCert() {
        return this.type == 3;
    }

    public boolean isCertFingerprint() {
        return this.type == 4;
    }

    public String toVerboseString() {
        return this.toString();
    }

    public String getVendor() {
        return null;
    }

    public String toVerboseHtml() {
        return null;
    }

    public String getNickname() {
        return null;
    }

    public boolean isSystemPrincipal() {
        return false;
    }

    public static int getZigPtr(Class clazz) {
        return -1;
    }
}

