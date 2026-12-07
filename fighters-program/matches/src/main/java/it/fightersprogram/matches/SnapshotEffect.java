package it.fightersprogram.matches;

/**
 * An effect card as it was when the match was played.
 *
 * @param type the engine effect type, e.g. {@code FRAME_TRAP}
 */
public record SnapshotEffect(String code, String name, String type) {
}
