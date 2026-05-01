/*
 * Decompiled with CFR 0.152.
 */
package netscape.security;

import netscape.security.Principal;
import netscape.security.Privilege;
import netscape.security.PrivilegeManager;

public class Target {
    private String name = null;
    private Principal prin = null;
    private String risk = null;
    private String riskColor = null;
    private String description = null;
    private String url = null;
    private Target[] targetAry = null;

    protected Target() {
        this(null, null, null, null, null, null, null);
    }

    public Target(String string, Principal principal) {
        this(string, principal, null, null, null, null, null);
    }

    public Target(String string) {
        this(string, null, null, null, null, null, null);
    }

    public Target(String string, Principal principal, Target[] targetArray) {
        this(string, principal, null, null, null, null, targetArray);
    }

    public Target(String string, Principal principal, String string2, String string3, String string4, String string5) {
        this(string, principal, string2, string3, string4, string5, null);
    }

    public Target(String string, Principal principal, String string2, String string3, String string4, String string5, Target[] targetArray) {
        this.name = string;
        this.prin = principal;
        this.risk = string2;
        this.riskColor = string3;
        this.description = string4;
        this.url = string5;
        this.targetAry = targetArray;
    }

    public final Target registerTarget() {
        return this;
    }

    public static Target findTarget(String string) {
        return new Target(string);
    }

    public static Target findTarget(String string, Principal principal) {
        return new Target(string, principal);
    }

    public static Target findTarget(Target target) {
        return target;
    }

    public Privilege checkPrivilegeEnabled(Principal[] principalArray, Object object) {
        PrivilegeManager privilegeManager = PrivilegeManager.getPrivilegeManager();
        privilegeManager.checkPrivilegeEnabled(this, object);
        return null;
    }

    public Privilege checkPrivilegeEnabled(Principal[] principalArray) {
        return this.checkPrivilegeEnabled(principalArray, null);
    }

    public Privilege checkPrivilegeEnabled(Principal principal, Object object) {
        PrivilegeManager privilegeManager = PrivilegeManager.getPrivilegeManager();
        privilegeManager.checkPrivilegeEnabled(this, object);
        return null;
    }

    public Privilege enablePrivilege(Principal principal, Object object) {
        PrivilegeManager privilegeManager = PrivilegeManager.getPrivilegeManager();
        privilegeManager.enablePrivilege(this, principal, object);
        return null;
    }

    public String getRisk() {
        return this.risk;
    }

    public String getRiskColor() {
        return this.riskColor;
    }

    public String getDescription() {
        return this.description;
    }

    public static Target getTargetFromDescription(String string) {
        return null;
    }

    public String getHelpUrl() {
        return this.url;
    }

    public String getDetailedInfo(Object object) {
        return null;
    }
}

