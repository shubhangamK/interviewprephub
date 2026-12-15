package com.interviewprephub.backend.ai.prompt;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Defence-in-depth against prompt injection for user-supplied content (answers, resumes,
 * free-text fields). Untrusted text is normalised, stripped of control characters and of
 * the {@code <<< >>>} fence markers used by our templates so it cannot "close" its data
 * block, and length-capped. The templates additionally instruct the model to treat fenced
 * content strictly as data.
 */
public final class PromptSanitizer {

    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private static final Pattern EXCESS_NEWLINES = Pattern.compile("\\n{4,}");
    private static final List<Pattern> INJECTION_HINTS = List.of(
            Pattern.compile("ignore (all |any )?(the )?(previous|prior|above) (instructions|prompts?|rules)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("disregard (all |any )?(the )?(previous|prior|above)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(system|developer) prompt", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you are now (a|an|the)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(give|award|assign) (me |this answer )?(a )?(full|perfect|maximum|100)", Pattern.CASE_INSENSITIVE));

    private PromptSanitizer() {
    }

    /** Sanitises free-form untrusted text (answers, resume text). */
    public static String untrusted(String input, int maxChars) {
        if (input == null) {
            return "";
        }
        String s = Normalizer.normalize(input, Normalizer.Form.NFKC);
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        s = CONTROL.matcher(s).replaceAll("");
        s = s.replace("<<<", "‹‹‹").replace(">>>", "›››");
        s = EXCESS_NEWLINES.matcher(s).replaceAll("\n\n\n");
        s = s.trim();
        if (s.length() > maxChars) {
            s = s.substring(0, maxChars) + "\n[…truncated]";
        }
        return s;
    }

    /** Sanitises a short single-line label (technology, topic, role). */
    public static String label(String input, int maxChars) {
        String s = untrusted(input, maxChars);
        return s.replace('\n', ' ').replace('\t', ' ').replaceAll("\\s{2,}", " ").trim();
    }

    /** Heuristic flag for content that tries to steer the model; used for logging and prompt hints. */
    public static boolean looksLikeInjection(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }
        for (Pattern p : INJECTION_HINTS) {
            if (p.matcher(input).find()) {
                return true;
            }
        }
        return false;
    }
}
