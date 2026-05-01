/*
 * Decompiled with CFR 0.152.
 */
package com.ms.win32;

import com.ms.dll.Callback;

// Win32 J++ shim — Windows-only browser-applet path; on Linux these are unreachable
// no-ops kept solely so the J++ DLL-loader code paths in client/src/* still compile.
public class User32 {
    public static int SetWindowLong(int var0, int var1, int var2) { return 0; }

    public static int GetWindowLong(int var0, int var1) { return 0; }

    public static int CallWindowProc(Callback var0, int var1, int var2, int var3, int var4) { return 0; }

    public static int SetCursor(int var0) { return 0; }

    public static int SetWindowLong(int n, int n2, Callback callback) { return 0; }

    public static boolean SetCursorPos(int var0, int var1) { return false; }

    public static int LoadCursor(int var0, int var1) { return 0; }

    public static int SendMessage(int var0, int var1, int var2, Object var3) { return 0; }

    public static int CallWindowProc(int n, int n2, int n3, int n4, int n5) { return 0; }

    public static int SetWindowLong(int n, int n2, Object object) { return 0; }
}

