# Card catalog

The 80 Fighters of the **"proposta di carte"** delivery of 22 November 2026: 16 per faction, 8 Comune / 4 Rara /
3 Epica / 1 Leggendaria. It replaces the roster of the DSG delivery of 9 November.

| Field | Source | Status |
|---|---|---|
| `name`, `country` | Faction documents (`Confederazione <faction>.pdf`): name and *Nazionalità* | Delivered |
| `class` | Faction documents: section (Combattenti, Assassini, Specialisti, Colossi, Sentinelle) | Delivered |
| `id` | Faction prefix + the character's number in its document (`AF01`–`AF16`, `EU`, `EA`, `IP`, `PA`) | Derived |
| Leggendaria | Faction documents and illustration names (`(Leggendaria)`) | Delivered |
| Other rarities | Per faction, Epica and then Rara assigned in turn to different classes, in document order; the rest Comune | **Provisional** |
| `stats` | Derived from the class profiles below | **Provisional** |
| `copy` | A sentence of the character's story in the faction document | **Provisional** |
| `image` | `images/<id>.webp`: the delivered PNG illustration converted to WebP 900x1200 | Delivered |

When the DSG confirm rarities, stats or copy, edit the JSON files: the startup import updates cards by code, so no
migration is needed (cards an admin created or edited are left alone). The rarity distribution per faction is checked
by `CatalogValidator`.

## Class profiles

Every class has a fixed tier for each stat. `def` is the card's health: the engine subtracts damage from it until the
card is knocked out.

| Class | Health (`def`) | Attack (`atk`) | Speed (`vel`) | Critical (`crt`) |
|---|---|---|---|---|
| Combattenti | medium | medium | medium | medium |
| Assassini | low | medium | high | medium |
| Colossi | medium | high | low | medium |
| Specialisti | medium | low | medium | high |
| Sentinelle | high | medium | low | medium |

Tier values of a Comune card:

| Tier | Health | Attack | Speed | Critical |
|---|---|---|---|---|
| low | 400 | 208 | 300 | — |
| medium | 620 | 250 | 500 | 250 |
| high | 840 | 320 | 750 | 960 |

- **Rarity** raises health and attack: Rara +4%, Epica +8%, Leggendaria +12%. Speed and critical stay with the class.
- **Each card is a small variation** of its class, so that every card in a class has its own stats:
  - force: up to ±2% of attack traded for the same share of health (more aggressive or sturdier);
  - tempo: up to ±4% of speed traded for the same share of critical (faster or more precise).
- Within the same rarity, a higher tier is at least 15% above a lower one, and cards of the same class and rarity stay
  within 15% of each other: `CardClassBalanceTest` checks both rules.
- The critical tiers are far apart because a critical hit only adds 50% damage and its chance caps at 40%: with a
  smaller gap the Specialisti could not make up for their low attack.
