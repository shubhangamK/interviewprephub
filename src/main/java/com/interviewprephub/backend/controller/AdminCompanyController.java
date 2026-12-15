package com.interviewprephub.backend.controller;

import com.interviewprephub.backend.entity.Company;
import com.interviewprephub.backend.entity.CompanyQuestion;
import com.interviewprephub.backend.repository.CompanyQuestionRepository;
import com.interviewprephub.backend.repository.CompanyRepository;
import com.interviewprephub.backend.util.AdminAccess;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Admin-only actions behind the website's admin page and admin delete buttons:
 * add a company interview question, delete one, and delete a company.
 * (These used to point at the old Django server, which never implemented the deletes.)
 */
@RestController
@RequestMapping("/api/admin")
public class AdminCompanyController {

    private final CompanyRepository companyRepository;
    private final CompanyQuestionRepository questionRepository;
    private final EntityManager entityManager;
    private final AdminAccess adminAccess;

    public AdminCompanyController(CompanyRepository companyRepository,
                                  CompanyQuestionRepository questionRepository,
                                  EntityManager entityManager,
                                  AdminAccess adminAccess) {
        this.companyRepository = companyRepository;
        this.questionRepository = questionRepository;
        this.entityManager = entityManager;
        this.adminAccess = adminAccess;
    }

    /** Body: {companies:[{name}], level, question, answer, description, role, min_experience, max_experience} */
    @PostMapping("/company-questions")
    @Transactional
    public ResponseEntity<?> createQuestion(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        if (!adminAccess.isAdmin(request)) return AdminAccess.forbidden();

        String question = text(body.get("question"));
        String answer = text(body.get("answer"));
        if (question.isBlank() || answer.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("detail", "Question and answer are required"));
        }

        Set<Company> companies = new LinkedHashSet<>();
        if (body.get("companies") instanceof List<?> list) {
            for (Object item : list) {
                String name = item instanceof Map<?, ?> m ? text(m.get("name")) : text(item);
                if (!name.isBlank()) companies.add(findOrCreateCompany(name));
            }
        }
        if (companies.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("detail", "At least one company is required"));
        }

        CompanyQuestion q = new CompanyQuestion();
        q.setCompanies(companies);
        q.setQuestion(question);
        q.setAnswer(answer);
        q.setDescription(text(body.get("description")));
        q.setRole(text(body.get("role")));
        String level = text(body.get("level"));
        if (!level.isBlank()) q.setLevel(CompanyQuestion.Level.valueOf(level));
        q.setMinExperience(number(body.get("min_experience"), 0));
        q.setMaxExperience(number(body.get("max_experience"), 5));
        CompanyQuestion saved = questionRepository.save(q);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", saved.getId(), "message", "Question created"));
    }

    @DeleteMapping("/company-questions/{id}")
    @Transactional
    public ResponseEntity<?> deleteQuestion(@PathVariable Long id, HttpServletRequest request) {
        if (!adminAccess.isAdmin(request)) return AdminAccess.forbidden();
        if (!questionRepository.existsById(id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("detail", "Question not found"));
        }
        questionRepository.deleteById(id); // the company link rows go with it (owning side of the many-to-many)
        return ResponseEntity.ok(Map.of("message", "Question deleted"));
    }

    /** Deletes the company and its links to questions; the questions themselves are kept. */
    @DeleteMapping("/companies/{id}")
    @Transactional
    public ResponseEntity<?> deleteCompany(@PathVariable Long id, HttpServletRequest request) {
        if (!adminAccess.isAdmin(request)) return AdminAccess.forbidden();
        if (!companyRepository.existsById(id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("detail", "Company not found"));
        }
        entityManager.createNativeQuery("DELETE FROM company_companyquestion_companies WHERE company_id = :id")
                .setParameter("id", id).executeUpdate();
        entityManager.createNativeQuery("DELETE FROM company_coding_question_companies WHERE company_id = :id")
                .setParameter("id", id).executeUpdate();
        companyRepository.deleteById(id);
        return ResponseEntity.ok(Map.of("message", "Company deleted"));
    }

    private Company findOrCreateCompany(String name) {
        return companyRepository.findAll().stream()
                .filter(c -> c.getName() != null && c.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElseGet(() -> {
                    Company c = new Company();
                    c.setName(name);
                    return companyRepository.save(c);
                });
    }

    private static String text(Object o) {
        return o == null ? "" : o.toString().trim();
    }

    private static int number(Object o, int fallback) {
        if (o instanceof Number n) return n.intValue();
        try {
            return o == null || o.toString().isBlank() ? fallback : Integer.parseInt(o.toString().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
