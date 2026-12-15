# AI features (InterviewPrepHub)

All endpoints live under `/api/ai`, need `Authorization: Bearer <JWT>`, and return
`{success, data, message, timestamp}`; errors return `{success:false, code, message, detail, fieldErrors?, retryAfterSeconds?}`.
Data is always scoped to the JWT user; another user's ids return 404.

| Method | Path | Purpose |
|---|---|---|
| GET | /api/ai/status | Active provider/model, configured flag |
| POST | /api/ai/questions/generate | A. Generate questions `{technology, topic?, difficulty, experienceLevel, questionTypes[], count 1-10}` |
| GET | /api/ai/questions?technology&source&page&size | Question bank (paged, size <= 50) |
| GET | /api/ai/questions/{id} | One question |
| POST | /api/ai/evaluations | B. Evaluate `{questionId \| question, answer, technology?, topic?, difficulty?, questionType?, language?}` |
| GET | /api/ai/evaluations, /{id} | Evaluation history |
| POST | /api/ai/mock-interviews | C. Start `{role, technology, difficulty, experienceLevel?, totalQuestions 3-12}` |
| POST | /api/ai/mock-interviews/{id}/answers | Answer `{turnId, answer}` -> evaluation + adapted next question / report |
| POST | /api/ai/mock-interviews/{id}/next-question | Retry next-question generation |
| POST | /api/ai/mock-interviews/{id}/complete | End early, final report |
| GET | /api/ai/mock-interviews, /{id} | Sessions (paged) / full session |
| GET | /api/ai/recommendations/insights | D. Weak/strong topics, concept gaps, practice questions (no AI cost) |
| POST | /api/ai/recommendations/roadmap | Roadmap `{targetRole?, weeks 1-12, hoursPerWeek 1-60}` |
| GET | /api/ai/recommendations/roadmap/latest | Latest roadmap (404 if none) |
| GET | /api/ai/recommendations/progress?days=30 | Daily score/answer series + interview scores |
| POST | /api/ai/resumes (multipart `file`) | E. Upload PDF/DOCX/TXT <= 5 MB -> extracted profile |
| GET/DELETE | /api/ai/resumes, /{id} | List / get / delete |
| POST | /api/ai/resumes/{id}/questions | Resume questions `{count, difficulty, focus: PROJECTS\|SKILLS\|EXPERIENCE\|MIXED, targetRole?}` |
| GET | /api/ai/usage?days=30 | Tokens, estimated cost, latency, failures per operation |

Status codes: 400 validation, 401 auth, 404 not found/not yours, 409 state conflict, 413/415 file,
422 content blocked, 429 rate limited (Retry-After), 502 bad AI output, 503 AI unavailable/not configured.

Architecture: `ai/provider` (AiProvider interface; Gemini + OpenAI-compatible) -> `ai/core/AiGateway`
(rate limit, cache, retries, JSON validation, usage logging) -> `serviceImpl/ai/*` -> `controller/ai/*`.
Prompts: `src/main/resources/prompts/*.txt`. Schema: Hibernate `ddl-auto=update`, reviewed DDL in
`src/main/resources/db/ai-features-schema.sql`. Configuration: see `.env.example`.
