ALTER TABLE auth_refresh_tokens
    ADD COLUMN family_id UUID,
    ADD COLUMN parent_token_id UUID REFERENCES auth_refresh_tokens(id),
    ADD COLUMN replaced_by_token_id UUID REFERENCES auth_refresh_tokens(id),
    ADD COLUMN reused_at TIMESTAMPTZ,
    ADD COLUMN compromised_at TIMESTAMPTZ;

UPDATE auth_refresh_tokens
SET family_id = id
WHERE family_id IS NULL;

ALTER TABLE auth_refresh_tokens
    ALTER COLUMN family_id SET NOT NULL;

CREATE INDEX idx_auth_refresh_tokens_family ON auth_refresh_tokens(family_id);

