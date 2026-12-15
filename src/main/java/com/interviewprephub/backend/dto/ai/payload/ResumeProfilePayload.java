package com.interviewprephub.backend.dto.ai.payload;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Structured information extracted from a resume. */
public record ResumeProfilePayload(
        @Size(max = 2000) String summary,
        Double totalExperienceYears,
        @Size(max = 150) String currentRole,
        @NotNull @Size(max = 80) List<@Valid Skill> skills,
        @NotNull @Size(max = 80) List<String> technologies,
        @NotNull @Size(max = 20) List<@Valid Experience> experience,
        @NotNull @Size(max = 25) List<@Valid Project> projects,
        @Size(max = 10) List<String> education) {

    public record Skill(@NotBlank @Size(max = 80) String name, @Size(max = 60) String category) {
    }

    public record Experience(@Size(max = 150) String company, @Size(max = 150) String role,
                             @Size(max = 80) String duration, @Size(max = 10) List<String> highlights) {
    }

    public record Project(@NotBlank @Size(max = 200) String name, @Size(max = 2000) String description,
                          @Size(max = 25) List<String> technologies, @Size(max = 150) String role,
                          @Size(max = 10) List<String> highlights) {
    }
}
