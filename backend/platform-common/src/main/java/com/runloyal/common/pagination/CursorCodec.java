package com.runloyal.common.pagination;

import com.runloyal.common.exception.ValidationException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

/**
 * Encodes the last row's (sort value, id) pair into an opaque URL-safe cursor.
 * The sort key and direction are embedded so a cursor cannot be replayed against a different ordering.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CursorCodec {

    private static final String SEPARATOR = "\n";

    public record Position(UUID id, String value) {}

    public static String encode(String sortKey, SortDirection direction, UUID id, String value) {
        String raw = String.join(SEPARATOR, sortKey, direction.name(), id.toString(), value);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static Position decode(String cursor, String expectedSortKey, SortDirection expectedDirection) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        String[] parts;
        try {
            parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split(SEPARATOR, 4);
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Malformed pagination cursor");
        }
        if (parts.length != 4) {
            throw new ValidationException("Malformed pagination cursor");
        }
        if (!parts[0].equals(expectedSortKey) || !parts[1].equals(expectedDirection.name())) {
            throw new ValidationException("Pagination cursor does not match the requested sort");
        }
        try {
            return new Position(UUID.fromString(parts[2]), parts[3]);
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Malformed pagination cursor");
        }
    }
}
