/*
 * Decompiled with CFR 0.152.
 */
package netscape.security;

import netscape.security.Principal;
import netscape.security.Privilege;
import netscape.security.PrivilegeManager;
import netscape.security.UserTarget;

public class ParameterizedTarget
extends UserTarget {
    protected ParameterizedTarget() {
    }

    public ParameterizedTarget(String string, Principal principal, String string2, String string3, String string4, String string5) {
        super(string, principal, string2, string3, string4, string5);
    }

    public String getDetailedInfo(Object object) {
        return null;
    }

    public Privilege enablePrivilege(Principal principal, Object object) {
        PrivilegeManager privilegeManager = PrivilegeManager.getPrivilegeManager();
        privilegeManager.enablePrivilege(this, principal, object);
        return null;
    }

    public Privilege checkPrivilegeEnabled(Principal[] principalArray, Object object) {
        PrivilegeManager privilegeManager = PrivilegeManager.getPrivilegeManager();
        privilegeManager.checkPrivilegeEnabled(this, object);
        return null;
    }
}

