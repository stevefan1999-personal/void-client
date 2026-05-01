/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  sun.plugin.resources.ResourceHandler
 */
package netscape.security;

import netscape.security.ForbiddenTargetException;
import netscape.security.Principal;
import netscape.security.PrivilegeTable;
import netscape.security.Target;

public class PrivilegeManager {
    public static final int PROPER_SUBSET = 1;
    public static final int EQUAL = 2;
    public static final int NO_SUBSET = 3;
    public static final int SIGNED_APPLET_DBNAME = 4;
    public static final int TEMP_FILENAME = 5;

    protected PrivilegeManager() {
    }

    public void checkPrivilegeEnabled(Target target) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void checkPrivilegeEnabled(Target target, Object object) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public static void enablePrivilege(String string) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void enablePrivilege(Target target) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void enablePrivilege(Target target, Principal principal) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void enablePrivilege(Target target, Principal principal, Object object) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void revertPrivilege(Target target) {
        PrivilegeManager.printErrorMessage();
    }

    public static void revertPrivilege(String string) {
        PrivilegeManager.printErrorMessage();
    }

    public void disablePrivilege(Target target) {
        PrivilegeManager.printErrorMessage();
    }

    public static void disablePrivilege(String string) {
        PrivilegeManager.printErrorMessage();
    }

    public static void checkPrivilegeGranted(String string) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void checkPrivilegeGranted(Target target) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void checkPrivilegeGranted(Target target, Object object) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public void checkPrivilegeGranted(Target target, Principal principal, Object object) throws ForbiddenTargetException {
        PrivilegeManager.printErrorMessage();
    }

    public boolean isCalledByPrincipal(Principal principal, int n) {
        PrivilegeManager.printErrorMessage();
        return false;
    }

    public boolean isCalledByPrincipal(Principal principal) {
        PrivilegeManager.printErrorMessage();
        return this.isCalledByPrincipal(principal, 1);
    }

    public static Principal getSystemPrincipal() {
        PrivilegeManager.printErrorMessage();
        return null;
    }

    public static PrivilegeManager getPrivilegeManager() {
        PrivilegeManager.printErrorMessage();
        return new PrivilegeManager();
    }

    public static Principal[] getMyPrincipals() {
        PrivilegeManager.printErrorMessage();
        return null;
    }

    public Principal[] getClassPrincipals(Class clazz) {
        PrivilegeManager.printErrorMessage();
        return null;
    }

    public boolean hasPrincipal(Class clazz, Principal principal) {
        PrivilegeManager.printErrorMessage();
        return false;
    }

    public int comparePrincipalArray(Principal[] principalArray, Principal[] principalArray2) {
        PrivilegeManager.printErrorMessage();
        return 3;
    }

    public boolean checkMatchPrincipal(Class clazz, int n) {
        PrivilegeManager.printErrorMessage();
        return false;
    }

    public boolean checkMatchPrincipal(Principal principal, int n) {
        PrivilegeManager.printErrorMessage();
        return false;
    }

    public boolean checkMatchPrincipal(Class clazz) {
        PrivilegeManager.printErrorMessage();
        return false;
    }

    public boolean checkMatchPrincipalAlways() {
        PrivilegeManager.printErrorMessage();
        return false;
    }

    public Principal[] getClassPrincipalsFromStack(int n) {
        PrivilegeManager.printErrorMessage();
        return null;
    }

    public PrivilegeTable getPrivilegeTableFromStack() {
        PrivilegeManager.printErrorMessage();
        return null;
    }

    private static void printErrorMessage() {
        // Original called sun.plugin.resources.ResourceHandler — unavailable in standalone builds.
    }
}

