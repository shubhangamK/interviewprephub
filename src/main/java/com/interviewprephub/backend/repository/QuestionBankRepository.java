package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.Question;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Read access to the existing curated {@code questions} table, used to avoid AI duplicates. */
@Repository
public interface QuestionBankRepository extends JpaRepository<Question, Long> {

    @Query("""
            select q.question from Question q
            where lower(q.domain) like lower(concat('%', :technology, '%'))
               or lower(q.subdomain) like lower(concat('%', :technology, '%'))
            """)
    List<String> findQuestionTexts(@Param("technology") String technology, Pageable pageable);
}
