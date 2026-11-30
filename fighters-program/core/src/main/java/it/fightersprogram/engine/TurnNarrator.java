package it.fightersprogram.engine;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Turns a logged round into sentences ready to show to the player. Kept apart from the combat logic so the wording
 * can change without touching the rules.
 */
public final class TurnNarrator {

    private static final String BUNDLE = "it.fightersprogram.engine.narration";
    private static final Locale LOCALE = Locale.ITALIAN;
    private static final int PLAYER_ONE = 1;
    private static final int PLAYER_TWO = 2;

    private final ResourceBundle messages = ResourceBundle.getBundle(BUNDLE, Locale.ROOT);

    public String narrate(TurnLog turn) {
        List<String> lines = new ArrayList<>();
        addEffects(lines, turn, true);
        addFactionAdvantage(lines, turn.fighterOne());
        addFactionAdvantage(lines, turn.fighterTwo());
        boolean advanced = turn.fighterOne().struckFirst() || turn.fighterTwo().struckFirst();
        addInitiative(lines, turn);
        if (advanced && turn.fighterTwo().struckFirst()) {
            addStrike(lines, turn.fighterTwo(), turn.fighterOne(), PLAYER_ONE, advanced);
            addStrike(lines, turn.fighterOne(), turn.fighterTwo(), PLAYER_TWO, advanced);
        } else {
            addStrike(lines, turn.fighterOne(), turn.fighterTwo(), PLAYER_TWO, advanced);
            addStrike(lines, turn.fighterTwo(), turn.fighterOne(), PLAYER_ONE, advanced);
        }
        addKnockout(lines, turn);
        addReplacement(lines, PLAYER_ONE, turn.replacementOne());
        addReplacement(lines, PLAYER_TWO, turn.replacementTwo());
        addEffects(lines, turn, false);
        return String.join("\n", lines);
    }

    private void addEffects(List<String> lines, TurnLog turn, boolean beforeStrikes) {
        turn.effects().stream()
                .filter(event -> event.beforeStrikes() == beforeStrikes)
                .forEach(event -> lines.add(effect(event)));
    }

    private String effect(EffectEvent event) {
        int player = event.player() == PlayerSide.ONE ? PLAYER_ONE : PLAYER_TWO;
        return format("effect." + event.kind().name(), player, event.effectName(), event.cardName(), event.amount());
    }

    private void addFactionAdvantage(List<String> lines, FighterLog fighter) {
        if (fighter.hasFactionAdvantage()) {
            lines.add(format("factionAdvantage", fighter.cardName(), fighter.printedAttack(),
                    fighter.effectiveAttack()));
        }
    }

    private void addInitiative(List<String> lines, TurnLog turn) {
        if (turn.fighterOne().struckFirst()) {
            lines.add(format("initiative", turn.fighterOne().cardName()));
        } else if (turn.fighterTwo().struckFirst()) {
            lines.add(format("initiative", turn.fighterTwo().cardName()));
        }
    }

    private void addStrike(List<String> lines, FighterLog attacker, FighterLog defender, int defendingPlayer,
            boolean advanced) {
        if (advanced && !attacker.struckFirst() && attacker.defenseAfter() == 0) {
            return;
        }
        if (attacker.hits() > 1) {
            lines.add(format("combo", attacker.cardName(), attacker.hits()));
        }
        if (attacker.criticalHit()) {
            lines.add(format("critical", attacker.cardName()));
        }
        if (defender.dodged()) {
            lines.add(format("dodge", defender.cardName(), attacker.cardName()));
        } else if (attacker.directHealthDamage() > 0) {
            lines.add(format("directHealth", attacker.cardName(), defendingPlayer, attacker.directHealthDamage()));
        } else {
            lines.add(strike(attacker, defender));
        }
        if (defender.reflectedDamage() > 0) {
            lines.add(format("reflected", defender.cardName(), defender.reflectedDamage(), attacker.cardName()));
        }
    }

    private String strike(FighterLog attacker, FighterLog defender) {
        return format("strike", attacker.cardName(), attacker.damageDealt(), defender.cardName(),
                defender.defenseAfter());
    }

    private void addKnockout(List<String> lines, TurnLog turn) {
        switch (turn.outcome()) {
            case FIRST_KNOCKED_OUT -> addSingleKnockout(lines, turn.fighterOne(), PLAYER_ONE, turn.healthDamage(),
                    turn.healthOneAfter());
            case SECOND_KNOCKED_OUT -> addSingleKnockout(lines, turn.fighterTwo(), PLAYER_TWO, turn.healthDamage(),
                    turn.healthTwoAfter());
            case DOUBLE_KNOCKOUT -> lines.add(format("doubleKnockout"));
            case NO_KNOCKOUT -> {
            }
        }
    }

    private void addSingleKnockout(List<String> lines, FighterLog loser, int player, int healthDamage,
            int healthAfter) {
        lines.add(format("knockout", loser.cardName()));
        if (healthDamage > 0) {
            lines.add(format("healthDamage", player, healthDamage, healthAfter));
        }
    }

    private void addReplacement(List<String> lines, int player, CardRef replacement) {
        if (replacement != null) {
            lines.add(format("replacement", player, replacement.name()));
        }
    }

    private String format(String key, Object... arguments) {
        return new MessageFormat(messages.getString(key), LOCALE).format(arguments);
    }
}
