package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.dto.ai.EvaluationDto;
import com.interviewprephub.backend.dto.ai.GeneratedQuestionDto;
import com.interviewprephub.backend.dto.ai.MockSessionDto;
import com.interviewprephub.backend.dto.ai.MockTurnDto;
import com.interviewprephub.backend.dto.ai.payload.CodingAnalysis;
import com.interviewprephub.backend.dto.ai.payload.MockReportPayload;
import com.interviewprephub.backend.entity.AnswerEvaluation;
import com.interviewprephub.backend.entity.GeneratedQuestion;
import com.interviewprephub.backend.entity.MockInterviewSession;
import com.interviewprephub.backend.entity.MockInterviewTurn;
import com.interviewprephub.backend.util.AiJson;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AiDtoMapper {

    private final AiJson json;

    public AiDtoMapper(AiJson json) {
        this.json = json;
    }

    public GeneratedQuestionDto toDto(GeneratedQuestion q) {
        return new GeneratedQuestionDto(q.getId(), q.getTechnology(), q.getTopic(), q.getDifficulty(),
                q.getExperienceLevel(), q.getQuestionType(), q.getSource(), q.getResumeId(), q.getQuestion(),
                q.getAnswer(), q.getExplanation(), q.getExample(), json.readList(q.getFollowUpQuestions()),
                json.readList(q.getKeyPoints()), q.getBasedOn(), q.getCreatedAt());
    }

    public EvaluationDto toDto(AnswerEvaluation e) {
        return new EvaluationDto(e.getId(), e.getQuestionId(), e.getMockSessionId(), e.getQuestionText(),
                e.getAnswerText(), e.getTechnology(), e.getTopic(), e.getDifficulty(), e.getQuestionType(),
                e.getOverallScore(),
                new EvaluationDto.ScoreBreakdown(e.getCorrectnessScore(), e.getCompletenessScore(), e.getDepthScore(),
                        e.getClarityScore(), e.getRelevanceScore()),
                json.readList(e.getStrengths()), json.readList(e.getWeaknesses()),
                json.readList(e.getMissingConcepts()), json.readList(e.getImprovements()),
                e.getIdealAnswer(), e.getSummary(), json.read(e.getCodingAnalysis(), CodingAnalysis.class),
                e.getCreatedAt());
    }

    public MockTurnDto toDto(MockInterviewTurn t) {
        return new MockTurnDto(t.getId(), t.getTurnNumber(), t.getQuestion(), t.getQuestionType(), t.getTopic(),
                t.getDifficulty(), t.getAnswer(), t.getScore(), t.getEvaluationId(), t.getAskedAt(), t.getAnsweredAt());
    }

    /**
     * @param turns        all turns of the session (ordered), or null for list views
     * @param includeTurns whether to include the full turn history
     */
    public MockSessionDto toDto(MockInterviewSession s, List<MockInterviewTurn> turns, boolean includeTurns) {
        MockTurnDto current = null;
        if (turns != null && !turns.isEmpty()) {
            MockInterviewTurn last = turns.get(turns.size() - 1);
            if (last.getAnsweredAt() == null) {
                current = toDto(last);
            }
        }
        List<MockTurnDto> turnDtos = includeTurns && turns != null ? turns.stream().map(this::toDto).toList() : null;
        MockReportPayload report = json.read(s.getReport(), MockReportPayload.class);
        return new MockSessionDto(s.getId(), s.getRole(), s.getTechnology(), s.getExperienceLevel(),
                s.getInitialDifficulty(), s.getCurrentDifficulty(), s.getStatus(), s.getTotalQuestions(),
                s.getQuestionsAnswered(), s.getAverageScore(), current, turnDtos, report, s.getStartedAt(),
                s.getCompletedAt());
    }
}
