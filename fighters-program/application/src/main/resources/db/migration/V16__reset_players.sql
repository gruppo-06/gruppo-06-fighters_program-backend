-- With effect cards a deck needs two owned effect cards, which no existing account has (#21).
-- Every account starts over: accounts, collections, decks, matches, trades, credits and friendships are deleted.
-- New registrations get the starter cards and three random effect cards; the admin is created again at startup.
-- Catalog tables (cards, sub-cards, effect cards, packs) do not reference app_user, so they are kept.
TRUNCATE TABLE app_user RESTART IDENTITY CASCADE;
