/*
 * Decompiled with CFR 0.152.
 */
package netscape.security;

import netscape.security.Principal;
import netscape.security.Privilege;
import netscape.security.PrivilegeManager;
import netscape.security.Target;

public class UserTarget
extends Target {
    public UserTarget() {
    }

    public UserTarget(String string, Principal principal, String string2, String string3, String string4, String string5) {
        super(string, principal, string2, string3, string4, string5);
    }

    public UserTarget(String string, Principal principal, String string2, String string3, String string4, String string5, Target[] targetArray) {
        super(string, principal, string2, string3, string4, string5, targetArray);
    }

    public Privilege enablePrivilege(Principal principal, Object object) {
        PrivilegeManager privilegeManager = PrivilegeManager.getPrivilegeManager();
        privilegeManager.enablePrivilege(this, principal, object);
        return null;
    }
}

