CREATE TABLE tasks (
    id           UUID PRIMARY KEY,
    title        VARCHAR(255) NOT NULL CHECK (title = btrim(title) AND btrim(title) <> ''),
    completed_at TIMESTAMPTZ  NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
