-- Spec 056: the tier lists of the verified players posted from the Discord Activity, each
-- under the short code posted with it, so that anyone can import one in the Activity. rows is the JSON array of the
-- rows, in their order: [{label, color, items: [player uuid, ...]}]. Kept for good.
CREATE TABLE tier_list (
    code              VARCHAR(6)   PRIMARY KEY,
    name              VARCHAR(64)  NOT NULL,
    author_discord_id VARCHAR(32)  NOT NULL,
    rows             JSONB        NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);
