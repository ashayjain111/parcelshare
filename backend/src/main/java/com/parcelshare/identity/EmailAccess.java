package com.parcelshare.identity;

import com.parcelshare.common.AppProps;
import java.util.Locale;
import java.util.Set;

final class EmailAccess {
    private static final Set<String> DEMO_ACCOUNTS = Set.of(
            "ananya@demo.local", "rahul@demo.local", "priya@demo.local");

    private EmailAccess() {
    }

    static boolean required(AppProps props) {
        return props.requireEmailVerification() || !props.allowDevDefaults();
    }

    static boolean isGmail(String email) {
        return email.toLowerCase(Locale.ROOT).matches("[^@\\s]+@gmail\\.com");
    }

    static boolean exempt(AppUser user, AppProps props) {
        return user.getRole() == AppUser.Role.ADMIN
                || (props.seedDemo() && DEMO_ACCOUNTS.contains(user.getEmail()));
    }

    static boolean canSignIn(AppUser user, AppProps props) {
        return !required(props) || exempt(user, props)
                || (isGmail(user.getEmail()) && user.isEmailVerified() && user.getVerifyToken() == null);
    }
}
