package com.optimize.elykia.tontine.application;

import com.optimize.common.securities.models.User;
import com.optimize.elykia.shared.security.UserProfilConstant;

/** Qui inscrit : le chef de recouvrement n'a pas les droits du gestionnaire sur ses propres inscriptions. */
public final class TontineEnrolmentActors {

    static final String RECOVERY_MANAGER_PROFILE = "RECOVERY_MANAGER";

    private TontineEnrolmentActors() {
    }

    public static boolean isManager(User user) {
        return user != null && (user.is(UserProfilConstant.GESTIONNAIRE)
                || user.is(UserProfilConstant.ADMIN)
                || user.is(UserProfilConstant.SU));
    }

    public static boolean isRecoveryManagerOnly(User user) {
        return user != null && user.is(RECOVERY_MANAGER_PROFILE) && !isManager(user);
    }

    public static boolean mayEnrolAfterClose(User user) {
        return isManager(user) || isRecoveryManagerOnly(user);
    }
}
