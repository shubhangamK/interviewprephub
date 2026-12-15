package com.interviewprephub.backend.service.ai;

import com.interviewprephub.backend.dto.ai.UsageDto;
import com.interviewprephub.backend.entity.User;

public interface AiUsageService {

    UsageDto usage(User user, int days);
}
