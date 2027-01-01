package site.easy.to.build.crm.service.contract;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;

/** Who is making a change, for the contract histories. */
final class LoggedInUser {

    private LoggedInUser() {
    }

    /** The username, the email address after a Google login, or "System" if nobody is logged in. */
    static String name() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return "System";
        }
        if (authentication.getPrincipal() instanceof OAuth2User googleUser && googleUser.getAttribute("email") != null) {
            return googleUser.getAttribute("email");
        }
        return authentication.getName();
    }
}
