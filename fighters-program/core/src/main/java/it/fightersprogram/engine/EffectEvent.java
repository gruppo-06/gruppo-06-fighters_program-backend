package it.fightersprogram.engine;

/**
 * Something an effect card did during a match.
 *
 * @param player        the player whose effect card it is
 * @param cardName      the fighter the event is about
 * @param amount        a number the event reports (defense restored, ...), zero when it has none
 * @param beforeStrikes whether it happened before the strikes of its round, rather than after the knockouts
 */
public record EffectEvent(
        PlayerSide player,
        String effectCode,
        String effectName,
        EffectEventKind kind,
        String cardName,
        int amount,
        boolean beforeStrikes) {
}
