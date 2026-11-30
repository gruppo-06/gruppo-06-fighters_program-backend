package it.fightersprogram.catalog;

/**
 * @param type what the card does in a match, one of the engine's effect types (e.g. {@code FRAME_TRAP})
 */
public record EffectCardView(String code, String name, String description, String type, String imageUrl) {
}
