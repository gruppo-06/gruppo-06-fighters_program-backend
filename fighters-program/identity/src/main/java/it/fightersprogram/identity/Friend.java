package it.fightersprogram.identity;

import java.time.OffsetDateTime;

public record Friend(long userId, String nickname, OffsetDateTime since) {
}
