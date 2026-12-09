-- Spec 070 (ADR-0056): matches enter only from the custom servers; the Discord match flow is removed.
-- The duel challenges, the queue and the parties go with their tables. Nothing else points to them
-- (duel_challenge.match_id points to match, never the reverse), so no other row is lost. No CASCADE: an
-- unexpected dependency makes this migration fail instead of being dropped with them. The rows stay readable in
-- the labeled dump the Deploy workflow takes before this version (REQ-070-12).
DROP TABLE duel_challenge_participant;
DROP TABLE duel_challenge;
DROP TABLE queue;
DROP TABLE party_invite;
DROP TABLE party_member;
DROP TABLE party;
