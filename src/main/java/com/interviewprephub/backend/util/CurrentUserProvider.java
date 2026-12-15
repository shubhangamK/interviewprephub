package com.interviewprephub.backend.util;

import com.interviewprephub.backend.entity.User;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves the authenticated user from the JWT-populated security context. AI endpoints always
 * scope data by this user and never trust a user id sent by the client.
 */
@Component
public class CurrentUserProvider {

    public User requireUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof User user) {
            return user;
        }
        throw new AuthenticationCredentialsNotFoundException("Authentication required");
    }
}
