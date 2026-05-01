/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  sun.plugin.javascript.JSContext
 */
package netscape.javascript;

import java.applet.Applet;
import netscape.javascript.JSException;

public abstract class JSObject {
    protected JSObject() {
    }

    public abstract Object call(String var1, Object[] var2) throws JSException;

    public abstract Object eval(String var1) throws JSException;

    public abstract Object getMember(String var1) throws JSException;

    public abstract void setMember(String var1, Object var2) throws JSException;

    public abstract void removeMember(String var1) throws JSException;

    public abstract Object getSlot(int var1) throws JSException;

    public abstract void setSlot(int var1, Object var2) throws JSException;

    public static JSObject getWindow(Applet applet) throws JSException {
        // Browser LiveConnect bridge requires sun.plugin.* which is unavailable in
        // standalone builds. Class224 (the only caller) is reached only from the
        // browser-applet boot path, never from Loader.main.
        throw new JSException();
    }
}

