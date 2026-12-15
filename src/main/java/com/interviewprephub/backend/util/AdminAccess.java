package com.interviewprephub.backend.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Checks whether a request comes from the site admin (by the email in its JWT). */
@Component
public class AdminAccess {

    public static final String ADMIN_EMAIL = "shubhangamk1@gmail.com";

    private final JwtUtil jwtUtil;

    public AdminAccess(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    public boolean isAdmin(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) return false;
        try {
            return ADMIN_EMAIL.equalsIgnoreCase(jwtUtil.extractUsername(header.substring(7)));
        } catch (Exception e) {
            return false;
        }
    }

    public static ResponseEntity<Map<String, String>> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("detail", "Only the admin can do this"));
    }
}
