package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiLogicTest {

    @Test
    void difficultyAdaptsToPerformance() {
        assertThat(MockInterviewServiceImpl.adapt(Difficulty.EASY, 85)).isEqualTo(Difficulty.MEDIUM);
        assertThat(MockInterviewServiceImpl.adapt(Difficulty.HARD, 95)).isEqualTo(Difficulty.HARD);
        assertThat(MockInterviewServiceImpl.adapt(Difficulty.MEDIUM, 65)).isEqualTo(Difficulty.MEDIUM);
        assertThat(MockInterviewServiceImpl.adapt(Difficulty.MEDIUM, 49)).isEqualTo(Difficulty.EASY);
        assertThat(MockInterviewServiceImpl.adapt(Difficulty.EASY, 10)).isEqualTo(Difficulty.EASY);
    }

    @Test
    void recommendationBands() {
        assertThat(MockInterviewServiceImpl.recommendation(90)).isEqualTo("STRONG_HIRE");
        assertThat(MockInterviewServiceImpl.recommendation(72)).isEqualTo("HIRE");
        assertThat(MockInterviewServiceImpl.recommendation(61)).isEqualTo("LEAN_HIRE");
        assertThat(MockInterviewServiceImpl.recommendation(50)).isEqualTo("LEAN_NO_HIRE");
        assertThat(MockInterviewServiceImpl.recommendation(20)).isEqualTo("NO_HIRE");
    }

    @Test
    void duplicateDetectionIgnoresCaseAndPunctuation() {
        assertThat(GeneratedQuestionWriter.hash("What is a HashMap?"))
                .isEqualTo(GeneratedQuestionWriter.hash("  what is a hashmap  "));
        assertThat(GeneratedQuestionWriter.hash("What is a HashMap?"))
                .isNotEqualTo(GeneratedQuestionWriter.hash("What is a TreeMap?"));
    }

    @Test
    void lenientEnumParsingFromModelOutput() {
        assertThat(AiEnums.questionType("system design", QuestionType.THEORETICAL)).isEqualTo(QuestionType.SYSTEM_DESIGN);
        assertThat(AiEnums.questionType("Coding", QuestionType.THEORETICAL)).isEqualTo(QuestionType.CODING);
        assertThat(AiEnums.questionType("weird", QuestionType.SCENARIO)).isEqualTo(QuestionType.SCENARIO);
        assertThat(AiEnums.difficulty("hard", Difficulty.EASY)).isEqualTo(Difficulty.HARD);
        assertThat(AiEnums.difficulty(null, Difficulty.MEDIUM)).isEqualTo(Difficulty.MEDIUM);
    }

    @Test
    void filenamesAreSanitised() {
        assertThat(ResumeServiceImpl.safeFilename("..\\..\\windows\\cv<script>.pdf")).isEqualTo("cv_script_.pdf");
        assertThat(ResumeServiceImpl.safeFilename(null)).isEqualTo("resume");
    }
}
