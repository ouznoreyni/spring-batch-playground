package sn.noreyni.springbatchplayground.dto;

import sn.noreyni.springbatchplayground.exception.InvalidRangeException;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.UUID;

/**
 * Encodes/decodes an opaque cursor token for keyset pagination.
 * Format: Base64("{createdAt}|{id}")
 */
public final class CursorUtil {

    private static final String SEPARATOR = "|";

    private CursorUtil() {}

    public static String encode(OffsetDateTime createdAt, UUID id) {
        String raw = createdAt.toString() + SEPARATOR + id.toString();
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static DecodedCursor decode(String cursor) {
        try {
            String raw = new String(
                    Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            OffsetDateTime createdAt = OffsetDateTime.parse(parts[0]);
            UUID id = UUID.fromString(parts[1]);
            return new DecodedCursor(createdAt, id);
        } catch (Exception e) {
            throw new InvalidRangeException("Invalid cursor: " + cursor);
        }
    }

    public record DecodedCursor(OffsetDateTime createdAt, UUID id) {}
}
