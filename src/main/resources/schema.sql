CREATE TABLE IF NOT EXISTS products (
    product_id VARCHAR PRIMARY KEY,
    product_name VARCHAR NOT NULL,
    description VARCHAR NOT NULL,
    media_urls VARCHAR NOT NULL,
    price DECIMAL(19, 4) NOT NULL CHECK (price >= 0),
    currency VARCHAR(3) NOT NULL
);
