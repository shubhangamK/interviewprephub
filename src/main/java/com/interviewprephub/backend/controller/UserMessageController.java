package com.interviewprephub.backend.controller;

import com.interviewprephub.backend.service.UserMessageService;
import com.interviewprephub.backend.util.AdminAccess;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/emails")
public class UserMessageController {

    @Autowired
    private UserMessageService userMessageService;

    @Autowired
    private AdminAccess adminAccess;

    @GetMapping("/")
    public ResponseEntity<?> getMessages(
            @RequestParam(value = "page", defaultValue = "1") int page,
            HttpServletRequest httpRequest) {
        if (!adminAccess.isAdmin(httpRequest)) return AdminAccess.forbidden();
        return ResponseEntity.ok(userMessageService.getMessages(page));
    }

    @PostMapping("/")
    public ResponseEntity<Map<String, Object>> submitMessage(@RequestBody Map<String, String> request) {
        String name = request.get("name");
        String email = request.get("email");
        String message = request.get("message");

        return ResponseEntity.ok(userMessageService.saveMessage(name, email, message));
    }

    @DeleteMapping("/delete/emails/{id}")
    public ResponseEntity<?> deleteMessage(@PathVariable Long id, HttpServletRequest httpRequest) {
        if (!adminAccess.isAdmin(httpRequest)) return AdminAccess.forbidden();
        userMessageService.deleteMessage(id);
        return ResponseEntity.ok().build();
    }
}
