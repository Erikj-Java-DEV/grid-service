CREATE TABLE IF NOT EXISTS products (
    product_id VARCHAR PRIMARY KEY,
    product_name VARCHAR NOT NULL,
    description VARCHAR NOT NULL,
    media_urls VARCHAR NOT NULL,
    price DECIMAL(19, 4) NOT NULL CHECK (price >= 0),
    currency VARCHAR(3) NOT NULL
);

CREATE TABLE IF NOT EXISTS grid_definitions (
    grid_id VARCHAR(40) PRIMARY KEY,
    revision BIGINT NOT NULL,
    grid_name VARCHAR NOT NULL,
    column_count INTEGER NOT NULL CHECK (column_count BETWEEN 1 AND 4),
    publication_present BOOLEAN NOT NULL,
    publication_from TIMESTAMP(9) WITH TIME ZONE,
    publication_to TIMESTAMP(9) WITH TIME ZONE,
    updated_at TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    CHECK (publication_present OR (publication_from IS NULL AND publication_to IS NULL)),
    CHECK (publication_from IS NULL OR publication_to IS NULL OR publication_from < publication_to)
);

CREATE TABLE IF NOT EXISTS grid_candidates (
    grid_id VARCHAR(40) NOT NULL REFERENCES grid_definitions (grid_id) ON DELETE CASCADE,
    candidate_order INTEGER NOT NULL CHECK (candidate_order BETWEEN 0 AND 299),
    slot_index INTEGER NOT NULL CHECK (slot_index BETWEEN 0 AND 59),
    product_id VARCHAR NOT NULL,
    PRIMARY KEY (grid_id, candidate_order)
);
