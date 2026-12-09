-- Spec 048 (ADR-0055): a community cashprize per eligible ranked season, kept as a ledger by hand. The system never
-- handles money: the cashprize admin records the donations he received on his own account. Amounts are whole
-- cents, percentages whole basis points (1 % = 100); a funding share is taken first, the split applies to the rest,
-- and whatever no player receives goes to the funding too.

-- The cashprize of a season: created when the season is first marked eligible.
CREATE TABLE cashprize (
    ranked_season_id      BIGINT      PRIMARY KEY REFERENCES ranked_season(id),
    eligible              BOOLEAN     NOT NULL,
    funding_share_bp      INT         NOT NULL DEFAULT 1000 CHECK (funding_share_bp BETWEEN 0 AND 10000),
    -- Set when the season is deactivated (REQ-048-10), with the figures frozen then.
    frozen_at             TIMESTAMPTZ NULL,
    total_cents           BIGINT      NULL,
    -- the funding share of the total and whatever no player receives
    funding_cents         BIGINT      NULL,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_by_discord_id VARCHAR(32) NOT NULL
);

-- The split: the share of the prize pool of each position, from the top.
CREATE TABLE cashprize_split_share (
    ranked_season_id BIGINT   NOT NULL REFERENCES cashprize(ranked_season_id),
    position         SMALLINT NOT NULL CHECK (position BETWEEN 1 AND 10),
    share_bp         INT      NOT NULL CHECK (share_bp >= 0),
    PRIMARY KEY (ranked_season_id, position)
);

-- A donation the cashprize admin recorded. Deleting one only sets deleted_at, so a total can always be rebuilt.
CREATE TABLE cashprize_donation (
    id                     BIGSERIAL    PRIMARY KEY,
    ranked_season_id       BIGINT       NOT NULL REFERENCES cashprize(ranked_season_id),
    -- The donor's Discord id when a member, NULL for a name typed by the admin.
    donor_discord_id       VARCHAR(32)  NULL,
    donor_name             VARCHAR(100) NOT NULL,
    amount_cents           BIGINT       NOT NULL CHECK (amount_cents > 0),
    anonymous              BOOLEAN      NOT NULL DEFAULT FALSE,
    recorded_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    recorded_by_discord_id VARCHAR(32)  NOT NULL,
    deleted_at             TIMESTAMPTZ  NULL
);
CREATE INDEX idx_cashprize_donation_season ON cashprize_donation (ranked_season_id, recorded_at DESC);

-- Every correction or deletion of a donation, with the donation before and after (REQ-048-12).
CREATE TABLE cashprize_donation_change (
    id                    BIGSERIAL   PRIMARY KEY,
    donation_id           BIGINT      NOT NULL REFERENCES cashprize_donation(id),
    action                VARCHAR(16) NOT NULL CHECK (action IN ('CORRECTED', 'DELETED')),
    before                JSONB       NOT NULL,
    after                 JSONB       NULL,
    changed_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    changed_by_discord_id VARCHAR(32) NOT NULL
);

-- The prizes frozen at the season's end: one per position that had a player (REQ-048-10, REQ-048-13).
CREATE TABLE cashprize_prize (
    ranked_season_id   BIGINT      NOT NULL REFERENCES cashprize(ranked_season_id),
    position           SMALLINT    NOT NULL CHECK (position BETWEEN 1 AND 10),
    player_uuid        UUID        NOT NULL REFERENCES player(uuid),
    share_bp           INT         NOT NULL,
    amount_cents       BIGINT      NOT NULL,
    paid_at            TIMESTAMPTZ NULL,
    paid_by_discord_id VARCHAR(32) NULL,
    PRIMARY KEY (ranked_season_id, position)
);

-- The settings of all cashprizes: one row.
CREATE TABLE cashprize_setting (
    id                    SMALLINT    PRIMARY KEY CHECK (id = 1),
    donation_link         TEXT        NULL,
    updated_at            TIMESTAMPTZ NULL,
    updated_by_discord_id VARCHAR(32) NULL
);
INSERT INTO cashprize_setting (id) VALUES (1);
