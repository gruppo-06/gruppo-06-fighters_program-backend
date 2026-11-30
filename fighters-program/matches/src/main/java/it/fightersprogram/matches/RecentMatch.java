package it.fightersprogram.matches;

import java.time.OffsetDateTime;

public record RecentMatch(String opponentNickname, String result, OffsetDateTime finishedAt) {
}
