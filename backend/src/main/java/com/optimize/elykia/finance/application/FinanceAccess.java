package com.optimize.elykia.finance.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;

/** Présence d'une permission sur le compte. Le droit ne se déduit jamais du nom du profil. */
public final class FinanceAccess {

    private FinanceAccess() {
    }

    public static boolean has(User user, String permission) {
        if (user == null || permission == null || user.getPermissions() == null) {
            return false;
        }
        for (UserPermission owned : user.getPermissions()) {
            if (owned != null && permission.equals(owned.getName())) {
                return true;
            }
        }
        return false;
    }
}
