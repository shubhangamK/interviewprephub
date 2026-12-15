package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.ai.core.AiCall;
import com.interviewprephub.backend.ai.core.AiGateway;
import com.interviewprephub.backend.ai.core.AiOperation;
import com.interviewprephub.backend.ai.core.AiResponseCacheService;
import com.interviewprephub.backend.ai.core.AiResult;
import com.interviewprephub.backend.ai.prompt.PromptSanitizer;
import com.interviewprephub.backend.config.ai.AiProperties;
import com.interviewprephub.backend.dto.ai.GenerateQuestionsResponse;
import com.interviewprephub.backend.dto.ai.ResumeDto;
import com.interviewprephub.backend.dto.ai.ResumeQuestionsRequest;
import com.interviewprephub.backend.dto.ai.payload.GeneratedQuestionsPayload;
import com.interviewprephub.backend.dto.ai.payload.ResumeProfilePayload;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.entity.UserResume;
import com.interviewprephub.backend.entity.enums.QuestionSource;
import com.interviewprephub.backend.entity.enums.QuestionType;
import com.interviewprephub.backend.exception.ConflictException;
import com.interviewprephub.backend.exception.InvalidFileException;
import com.interviewprephub.backend.exception.ResourceNotFoundException;
import com.interviewprephub.backend.repository.GeneratedQuestionRepository;
import com.interviewprephub.backend.repository.UserResumeRepository;
import com.interviewprephub.backend.service.ai.ResumeService;
import com.interviewprephub.backend.util.AiJson;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ResumeServiceImpl implements ResumeService {

    static final String RESUME_TECHNOLOGY = "Resume";
    private static final int MIN_TEXT_CHARS = 100;
    private static final int MAX_STORED_TEXT = 30_000;
    private static final int MAX_PROMPT_TEXT = 15_000;

    private final AiGateway gateway;
    private final UserResumeRepository resumes;
    private final GeneratedQuestionRepository questions;
    private final GeneratedQuestionWriter writer;
    private final ResumeTextExtractor extractor;
    private final AiDtoMapper mapper;
    private final AiJson json;
    private final AiProperties properties;

    public ResumeServiceImpl(AiGateway gateway, UserResumeRepository resumes, GeneratedQuestionRepository questions,
                             GeneratedQuestionWriter writer, ResumeTextExtractor extractor, AiDtoMapper mapper,
                             AiJson json, AiProperties properties) {
        this.gateway = gateway;
        this.resumes = resumes;
        this.questions = questions;
        this.writer = writer;
        this.extractor = extractor;
        this.mapper = mapper;
        this.json = json;
        this.properties = properties;
    }

    @Override
    public ResumeDto upload(MultipartFile file, User user) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Please choose a resume file to upload.", false);
        }
        long maxBytes = properties.getResume().getMaxSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new InvalidFileException("The resume exceeds the maximum size of " + (maxBytes / (1024 * 1024)) + " MB.", false);
        }
        if (resumes.countByUserId(user.getId()) >= properties.getResume().getMaxPerUser()) {
            throw new ConflictException("You can store up to " + properties.getResume().getMaxPerUser()
                    + " resumes. Delete an existing one first.");
        }
        String filename = safeFilename(file.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new InvalidFileException("The uploaded file could not be read.", false);
        }

        ResumeTextExtractor.Format format = extractor.detect(filename, bytes);
        String text = extractor.extract(format, bytes);
        if (text.length() < MIN_TEXT_CHARS) {
            throw new InvalidFileException("Not enough readable text was found. Scanned/image-only resumes are not supported.", false);
        }
        String stored = text.length() > MAX_STORED_TEXT ? text.substring(0, MAX_STORED_TEXT) : text;
        String contentHash = AiResponseCacheService.sha256(stored);

        Map<String, String> vars = Map.of("resumeText", PromptSanitizer.untrusted(stored, MAX_PROMPT_TEXT));
        // Re-uploading the same resume content re-uses the cached extraction.
        AiResult<ResumeProfilePayload> result = gateway.generate(new AiCall<>(AiOperation.RESUME_EXTRACTION,
                "resume-extraction", vars, ResumeProfilePayload.class, user.getEmail(), contentHash, 0.1));

        UserResume resume = new UserResume();
        resume.setUserId(user.getId());
        resume.setOriginalFilename(filename);
        resume.setContentType(contentTypeFor(format));
        resume.setSizeBytes(file.getSize());
        resume.setContentHash(contentHash);
        resume.setExtractedText(stored);
        resume.setProfileJson(json.write(clean(result.value())));
        return toDto(resumes.save(resume));
    }

    @Override
    public List<ResumeDto> list(User user) {
        return resumes.findByUserIdOrderByCreatedAtDesc(user.getId()).stream().map(this::toDto).toList();
    }

    @Override
    public ResumeDto get(Long id, User user) {
        return toDto(load(id, user));
    }

    @Override
    @Transactional
    public void delete(Long id, User user) {
        UserResume resume = load(id, user);
        questions.detachResume(user.getId(), resume.getId());
        resumes.delete(resume);
    }

    @Override
    public GenerateQuestionsResponse generateQuestions(Long resumeId, ResumeQuestionsRequest request, User user) {
        UserResume resume = load(resumeId, user);
        ResumeProfilePayload profile = json.read(resume.getProfileJson(), ResumeProfilePayload.class);
        if (profile == null) {
            throw new ConflictException("This resume has no extracted profile. Please upload it again.");
        }
        int count = request.countOrDefault();
        List<String> recent = questions.recentQuestionTexts(user.getId(), RESUME_TECHNOLOGY, PageRequest.of(0, 30));

        Map<String, String> vars = new HashMap<>();
        vars.put("count", String.valueOf(count));
        vars.put("difficulty", request.difficulty().name());
        vars.put("focus", request.focusOrDefault().name());
        vars.put("targetRole", request.targetRole() == null || request.targetRole().isBlank()
                ? (profile.currentRole() == null ? "Software Engineer" : PromptSanitizer.label(profile.currentRole(), 80))
                : PromptSanitizer.label(request.targetRole(), 80));
        vars.put("profile", PromptSanitizer.untrusted(json.write(profile), 10_000));
        vars.put("avoidList", recent.isEmpty() ? "(none)"
                : recent.stream().map(q -> "- " + PromptSanitizer.label(q, 250)).collect(Collectors.joining("\n")));

        AiResult<GeneratedQuestionsPayload> result = gateway.generate(new AiCall<>(AiOperation.RESUME_QUESTIONS,
                "resume-questions", vars, GeneratedQuestionsPayload.class, user.getEmail(), null, 0.8));
        GeneratedQuestionWriter.WriteResult written = writer.persist(user.getId(), result.value().questions(),
                new GeneratedQuestionWriter.Defaults(RESUME_TECHNOLOGY, "Resume deep-dive", request.difficulty(), null,
                        QuestionType.SCENARIO, QuestionSource.RESUME, resume.getId()),
                count);
        return new GenerateQuestionsResponse(written.saved().stream().map(mapper::toDto).toList(), count,
                written.duplicatesSkipped(), result.provider(), result.model());
    }

    private UserResume load(Long id, User user) {
        return resumes.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));
    }

    private ResumeDto toDto(UserResume r) {
        return new ResumeDto(r.getId(), r.getOriginalFilename(), r.getSizeBytes(),
                json.read(r.getProfileJson(), ResumeProfilePayload.class), r.getCreatedAt());
    }

    private static ResumeProfilePayload clean(ResumeProfilePayload p) {
        return new ResumeProfilePayload(p.summary(), p.totalExperienceYears(), p.currentRole(),
                p.skills(), AiJson.clean(p.technologies(), 60, 80), p.experience(), p.projects(),
                AiJson.clean(p.education(), 10, 300));
    }

    static String safeFilename(String original) {
        String name = StringUtils.getFilename(original == null ? "" : original.replace('\\', '/'));
        if (name == null || name.isBlank()) {
            name = "resume";
        }
        name = name.replaceAll("[^\\p{L}\\p{N} ._()-]", "_");
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    private static String contentTypeFor(ResumeTextExtractor.Format format) {
        return switch (format) {
            case PDF -> "application/pdf";
            case DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case TXT -> "text/plain";
        };
    }
}
