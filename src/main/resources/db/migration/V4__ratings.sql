-- When she agreed; a visit can be rated only if it was really agreed, also after a later cancellation
ALTER TABLE booking ADD COLUMN accepted_at timestamptz;
UPDATE booking SET accepted_at = updated_at WHERE status = 'ACCEPTED';

CREATE TABLE rating (
    id         uuid PRIMARY KEY,
    booking_id uuid        NOT NULL REFERENCES booking (id) ON DELETE CASCADE,
    author_id  uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    subject_id uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    stars      smallint    NOT NULL CHECK (stars BETWEEN 1 AND 5),
    updated_at timestamptz NOT NULL,
    UNIQUE (booking_id, author_id),
    CHECK (author_id <> subject_id)
);
CREATE INDEX ix_rating_subject ON rating (subject_id);
