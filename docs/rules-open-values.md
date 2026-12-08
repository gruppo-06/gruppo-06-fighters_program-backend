# Base-mode rules: open values (SWD_EN01, #11)

Values the engine and the deck validator need. **Status "Provisional"** means the backend picked a value so the
game is playable; the DSG still have to confirm or replace it (#23, #24). All values live in one place:
`fighters-program/application/src/main/resources/application.properties` (`game.rules.*`, `game.deck.*`).

DSG sources on the Drive (`02_Game-Design`): *Regolamento di gioco*, *Meccaniche di gioco* and *Bilanciamento di gioco*.
They fix the base-mode mechanics (simultaneous strikes, residual DEF kept, +5% ATK for the favoured faction, health
damage as the survivor's attack minus the loser's DEF before the hit) and list as still open: starting health, deck
size and constraints, turn limit, outcome when a deck runs out or the limit is reached, and how to round the +5%.

| Value | Property | Provisional value | Status | Rationale |
|---|---|---|---|---|
| Starting health | `game.rules.starting-health` | 1500 | Provisional | A player has far more health than a fighter (about 2.4 times a medium one), so a match runs through most of the deck and the effect cards shuffled into it actually come up: 4000 simulated matches with the rebalanced catalog last 15 turns, 81% end by health, 19% by an exhausted deck. With 500 a match lasted 5 turns and an effect card came up in only 28% of them |
| Deck size | `game.deck.size` | 10 | Provisional | The DSG documents mention 95 cards per player including the 15 Effect cards of the advanced mode, composition still open; the delivered catalog has 80 Fighters, so 10 keeps a match short and readable in the replay |
| Max copies of one card | `game.deck.max-copies` | 2 | Provisional | Variety in the deck while still allowing a favourite card twice |
| Max Epic cards | `game.deck.max-epic` | 2 | Provisional | Only 3 Epic per faction exist |
| Max Legendary cards | `game.deck.max-legendary` | 1 | Provisional | Only 1 Legendary per faction exists |
| Power budget | `game.deck.power-budget` | 18 (Comune 1, Rara 2, Epica 3, Leggendaria 5) | Provisional | Blocks a deck of only strong cards; 1 Leg + 2 Epic + 3 Rare + 4 Common = 21 is rejected, 1 Leg + 1 Epic + 2 Rare + 6 Common = 18 is accepted |
| Faction bonus | `game.rules.faction-bonus-percent` | 5 | Provisional (DSG) | The DSG documents call the +5% a playtest hypothesis |
| Bonus rounding | engine (`RoundResolver`) | Rounded half up on every hit (211 → 222) | Provisional | The DSG balance analysis keeps the decimals; with them IP16 vs EA02 ends in a double KO, with rounding Arjun wins in round 3. Four pairs of the catalog change outcome: the DSG must pick one |
| Health damage | engine (`MatchEngine`) | Attack with bonus minus the loser's defense before the lethal hit | Provisional | Same convention as the DSG worked examples |
| Turn limit | `game.rules.max-turns` | 20 | Provisional | A turn ends at a knockout, so a 10-card match has at most 19 turns: the limit is a safety net |
| Outcome at the turn limit | engine | Healthier player wins, equal health is a draw | Provisional | |
| Outcome when a deck runs out | engine | The player who cannot replace a knocked-out card loses; both at once: decided by health | Provisional | |
| Max decks per user | `game.deck.max-per-user` | 10 | Decided | From #57 |

## Advanced mode (engine `AdvancedRuleSet`)

| Value | Provisional value | Status | Rationale |
|---|---|---|---|
| First striker | A seeded coin, kept while the same two cards face each other | Provisional | Speed used to decide it: any speed advantage, even of one point, meant always striking first, which made fast classes dominate |
| Dodge chance | 5% + 1% every 15 points of the defender's speed above the attacker's, from 0% to 40% | Provisional | Speed now pays off through dodging (750 vs 300 → 35%, 750 vs 500 → 21.7%) |
| Critical chance | 5% + 0.035% per point of critical, up to 40% | Provisional | Unchanged |
| Critical damage | ×2 | Provisional | With ×1.5 a high critical could not make up for the low attack of the Specialisti |
| Damage variance | 85%–115% of the attack | Provisional | Unchanged |

Card stats follow the class profiles in `application/src/main/resources/catalog/README.md`. With these rules, 2000
simulated matches per pair of single-class decks (same rarity, no faction bonus) give every class an average score
between about 43% and 56%.

## Effect cards (advanced mode, #21)

A deck holds two effect cards (`game.deck.effect-cards`), owned by the player: every new account gets three at random.
They are shuffled among the fighters with the match seed; a drawn effect card is played on the fighter drawn right
after it. Values live in the engine (`EffectRules`), descriptions in `V15__effect_cards.sql`.

| Card | Provisional rule | Source |
|---|---|---|
| 3 / 6 / 10 Hit Combo | The first strike becomes 3 hits at 70%, 6 at 37%, 10 at 24% of the attack; each hit can be dodged or critical | 3 and 10 Hit from the DSG description, 6 Hit tuned |
| Time Up | The card in play with less defense is knocked out; its player loses health equal to the other card's attack | Health loss added: without it the card lost matches |
| Arcade Challenge | +40% defense on every knockout | Tuned |
| Final Move | Strikes hit the opposing player's health for 50% of the damage | DSG |
| Frame Trap | Takes 50% of the damage | DSG |
| Perfect Input | One strike is a critical hit that cannot be dodged | DSG |
| Random Character | Swaps the fighter with a random one still in the deck | DSG |
| Match Up | Swaps the piles still to draw | DSG |
| Rematch | Comes back once with 50% defense; that knockout costs no health | Health rule added: without it the card lost matches |
| Combo Breaker | Cancels the effects on the opposing card in play | DSG |
| Punish | Reflects 30% of the damage taken | DSG |
| Super Meter | +15% attack per round on the field, up to +75% | Tuned |
| Continue? | 25% chance the knocked-out fighter goes back into the deck, once | DSG |

4000 simulated matches per card (random 10-fighter decks, two effect cards each, starting health 1500), measured
against a deck with two random effect cards: Frame Trap +7 points, Match Up +4, the combos +2.5 to +3.3, Perfect Input,
Final Move, Time Up and Rematch within ±2, Arcade Challenge and Super Meter about −2, Random Character, Combo Breaker,
Punish and Continue? about −4. Frame Trap at 60% damage taken would drop to +4; doubling Punish or Continue? barely
helps them, since what they do is weak, not their numbers.

## Economy: open values (SWD_EC01 #13, SWD_EC02 #9)

Credit values live in `application.properties` (`game.credits.*`); pack prices and contents in
`V9__seed_packs.sql` and, from then on, in the admin endpoints (`/api/admin/packs`). The DSG still have to confirm
them with DSG_MO01, DSG_MO02 and DSG_MO03.

| Value | Property | Provisional value | Status | Rationale |
|---|---|---|---|---|
| Welcome bonus | `game.credits.welcome` | 500 | Provisional | Five Base packs, or one Leggendario |
| Match win | `game.credits.match-win` | 50 | Provisional | A draw gives nothing |
| Daily streak | `game.credits.daily-streak` | 10, 15, 20, 25, 30, 40, 50 | Provisional | Day 8 and later stay at 50; the game day is Europe/Rome |
| Pacchetto Base | `V9__seed_packs.sql` | 100 credits: 4 Comune, 1 Rara | Provisional | Prices taken from the frontend mock of the Negozio |
| Pacchetto Avanzato | `V9__seed_packs.sql` | 220 credits: 5 Comune, 2 Rara, 1 Epica | Provisional | |
| Pacchetto Leggendario | `V9__seed_packs.sql` | 500 credits: 6 Comune, 2 Rara, 1 Epica, 1 Leggendaria | Provisional | |
| Draw within a rarity | `PackOpeningService` | Uniform, with replacement, among the active cards of the rarity | Provisional | Effect cards are not in packs yet (advanced mode) |

## Card roster: open values (#185)

Since 22 November 2026 the catalog is the **"proposta di carte"** roster (see
`fighters-program/application/src/main/resources/catalog/README.md`). Its documents give names, nationalities, classes
and the legendary of each faction; everything else is provisional.

| Value | Where | Provisional value | Status | Rationale |
|---|---|---|---|---|
| Rarity of non-legendary cards | `catalogo-*.json` | 8 Comune, 4 Rara, 3 Epica per faction; Epica and Rara spread over different classes in document order | Provisional (DSG) | Same distribution as the previous delivery, which the deck rules and packs assume |
| Card stats | `catalogo-*.json` | Values of the previous catalog's cards with the same class and rarity | Provisional (DSG) | Keeps the balance the DSG tuned per class and rarity |
| Card copy | `catalogo-*.json` | A sentence of the character's story | Provisional (DSG) | |

## Progression: trophies, daily challenges, battle pass (#167-#176)

The progression module reads these values from `progression/trophies.json`, `progression/daily-challenges.json` and
`application.properties` (`game.daily-challenges.*`, `game.battle-pass.*`). The backend picked them so the features are
playable; the DSG still have to confirm or replace them.

### Trophies

Trophies pay their credits once, on claim. Progress is capped at the target, and a trophy can be claimed only once per
player. Credits use the `TROPHY` ledger type.

| Value | Where | Provisional value | Status | Rationale |
|---|---|---|---|---|
| Prima vittoria (`FIRST_WIN`) | `trophies.json` | Win 1 match, 50 credits | Provisional | Same as a match win (`game.credits.match-win`) |
| Vinci 5 partite (`WIN_5_MATCHES`) | `trophies.json` | Win 5 matches, 100 credits | Provisional | Five wins pay twice a single win |
| Veterano (`VETERAN`) | `trophies.json` | Play 20 matches, 150 credits | Provisional | Rewards a steady play history |
| Collezionista (`COLLECTOR`) | `trophies.json` | Own 40 different cards, 200 credits | Provisional | Largest reward, for the longest goal |

### Daily challenges

Each player gets a fixed set of challenges for the whole game day (Europe/Rome), which ends at midnight. The set is drawn
from the six templates with a seed made of the player and the date, so it is stable across reads. Each finished match advances `PLAY_MATCHES` challenges, and only a win advances `WIN_MATCHES` challenges.
Credits use the `DAILY_CHALLENGE` ledger type.

| Value | Where | Provisional value | Status | Rationale |
|---|---|---|---|---|
| Challenges per day | `game.daily-challenges.per-day` | 3 | Provisional | Three quick goals a day, without flooding the screen |
| Play 1 / 3 / 5 matches | `daily-challenges.json` | 10 / 20 / 30 credits | Provisional | The reward grows with the target |
| Win 1 / 2 / 3 matches | `daily-challenges.json` | 15 / 30 / 45 credits | Provisional | Winning is harder than playing, so win goals pay more than play goals |

### Battle pass

Every finished match inside the season gives XP to both players, and the winner gets extra XP. A match after the season
ends awards nothing. Reached levels can be claimed until the claim grace ends, then claims are refused. Credit rewards
use the `BATTLE_PASS` ledger type.

| Value | Where | Provisional value | Status | Rationale |
|---|---|---|---|---|
| Season code | `game.battle-pass.season-code` | `S1` | Provisional (#173) | First season |
| Season window | `game.battle-pass.starts-on`, `ends-on` | 1 December 2026 to 28 February 2027 (game days, Europe/Rome) | Provisional (#173) | Three months, like a quarter |
| XP per match | `game.battle-pass.xp-per-match` | 50 for each player, draws included | Provisional (#173) | A played match always moves the pass |
| XP per win | `game.battle-pass.xp-per-win` | 50 extra for the winner (100 XP for a win) | Provisional (#173) | A win moves the pass twice as far as a draw or a loss |
| Level thresholds (total season XP) | `game.battle-pass.levels` | 100, 250, 450, 700, 1000, 1400, 1900, 2500, 3200, 4000 | Provisional (#173) | Level 10 needs 40 wins or 80 played matches in the season |
| Rewards | `game.battle-pass.rewards[N]` | L1 50 credits, L2 60, L3 skin `SK_AV_001`, L4 80, L5 100, L6 120, L7 skin `SK_AV_002`, L8 160, L9 180, L10 250 credits | Provisional (#173) | Credits rise with the level, and the skins are the two avatars at levels 3 and 7 |
| Claim grace | `game.battle-pass.claim-grace-days` | 7 days after the season ends, so claims close on 7 March 2027 | Provisional (#173) | A week to claim the levels reached in the last days |

