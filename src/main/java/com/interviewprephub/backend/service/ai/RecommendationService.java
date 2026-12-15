package com.interviewprephub.backend.service.ai;

import com.interviewprephub.backend.dto.ai.InsightsDto;
import com.interviewprephub.backend.dto.ai.ProgressDto;
import com.interviewprephub.backend.dto.ai.RoadmapDto;
import com.interviewprephub.backend.dto.ai.RoadmapRequest;
import com.interviewprephub.backend.entity.User;

public interface RecommendationService {

    InsightsDto insights(User user);

    RoadmapDto generateRoadmap(RoadmapRequest request, User user);

    RoadmapDto latestRoadmap(User user);

    ProgressDto progress(User user, int days);
}
