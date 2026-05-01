/*
 * Decompiled with CFR 0.152.
 */
package netscape.security;

import java.util.Enumeration;
import java.util.Hashtable;
import netscape.security.Privilege;
import netscape.security.Target;

public class PrivilegeTable {
    Hashtable table = new Hashtable();

    public int size() {
        return this.table.size();
    }

    public boolean isEmpty() {
        return this.table.isEmpty();
    }

    public Enumeration keys() {
        return this.table.keys();
    }

    public Enumeration elements() {
        return this.table.elements();
    }

    public Privilege get(Object object) {
        return (Privilege)this.table.get(object);
    }

    public Privilege get(Target target) {
        return this.get((Object)target);
    }

    public Privilege put(Object object, Privilege privilege) {
        return (Privilege) this.table.put(object, privilege);
    }

    public Privilege put(Target target, Privilege privilege) {
        return (Privilege) this.table.put(target, privilege);
    }

    public Privilege remove(Object object) {
        return (Privilege)this.table.remove(object);
    }

    public Privilege remove(Target target) {
        return (Privilege)this.table.remove(target);
    }

    public void clear() {
        this.table.clear();
    }
}

