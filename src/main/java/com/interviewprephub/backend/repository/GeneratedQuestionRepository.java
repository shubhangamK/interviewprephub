package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.GeneratedQuestion;
import com.interviewprephub.backend.entity.enums.QuestionSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface GeneratedQuestionRepository extends JpaRepository<GeneratedQuestion, Long> {

    Optional<GeneratedQuestion> findByIdAndUserId(Long id, Long userId);

    @Query("""
            select q from GeneratedQuestion q
            where q.userId = :userId
              and (:technology is null or lower(q.technology) = lower(cast(:technology as string)))
              and (:source is null or q.source = :source)
            order by q.createdAt desc
            """)
    Page<GeneratedQuestion> search(@Param("userId") Long userId,
                                   @Param("technology") String technology,
                                   @Param("source") QuestionSource source,
                                   Pageable pageable);

    @Query("select q.contentHash from GeneratedQuestion q where q.userId = :userId and q.contentHash in :hashes")
    Set<String> findExistingHashes(@Param("userId") Long userId, @Param("hashes") Collection<String> hashes);

    @Query("""
            select q.question from GeneratedQuestion q
            where q.userId = :userId and lower(q.technology) = lower(:technology)
            order by q.createdAt desc
            """)
    List<String> recentQuestionTexts(@Param("userId") Long userId,
                                     @Param("technology") String technology,
                                     Pageable pageable);

    /** Questions in the given technologies that the user never answered or scored below the threshold on. */
    @Query("""
            select q from GeneratedQuestion q
            where q.userId = :userId and lower(q.technology) in :technologies
              and not exists (
                  select 1 from AnswerEvaluation e
                  where e.questionId = q.id and e.userId = :userId and e.overallScore >= :threshold)
            order by q.createdAt desc
            """)
    List<GeneratedQuestion> findPracticeCandidates(@Param("userId") Long userId,
                                                   @Param("technologies") Collection<String> technologies,
                                                   @Param("threshold") int threshold,
                                                   Pageable pageable);

    @Modifying
    @Transactional
    @Query("update GeneratedQuestion q set q.resumeId = null where q.userId = :userId and q.resumeId = :resumeId")
    int detachResume(@Param("userId") Long userId, @Param("resumeId") Long resumeId);
}
