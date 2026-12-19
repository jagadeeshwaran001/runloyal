package com.runloyal.common.pagination;

import com.runloyal.common.exception.ValidationException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Locale;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SearchPatterns {

    public static final char ESCAPE = '\\';
    public static final int MAX_TERM_LENGTH = 100;

    /** Trimmed, lower-cased search term, or {@code null} when nothing meaningful was supplied. */
    public static String normalize(String term) {
        if (term == null || term.isBlank()) {
            return null;
        }
        String trimmed = term.trim();
        if (trimmed.length() > MAX_TERM_LENGTH) {
            throw new ValidationException("search must be at most " + MAX_TERM_LENGTH + " characters");
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    /** Case-insensitive "contains" LIKE pattern with wildcard characters escaped using {@link #ESCAPE}. */
    public static String contains(String normalizedTerm) {
        String escaped = normalizedTerm
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
