CREATE TABLE IF NOT EXISTS vans (
    email VARCHAR(255) PRIMARY KEY,
    phone VARCHAR(20) NOT NULL DEFAULT '',
    model_name VARCHAR(255) NOT NULL,
    van_type VARCHAR(50) NOT NULL,
    size_model VARCHAR(50) NOT NULL,
    base_price DOUBLE NOT NULL,
    client_balance DOUBLE NOT NULL DEFAULT 0.0,
    licenses_count INT DEFAULT 1,
    promo_code VARCHAR(100),
    promo_discount DOUBLE DEFAULT 0.0
);

CREATE TABLE IF NOT EXISTS van_loaders (
    id INT AUTO_INCREMENT PRIMARY KEY,
    van_email VARCHAR(255) NOT NULL,
    loader_name VARCHAR(255) NOT NULL,
    loader_price DOUBLE NOT NULL,
    expiration_date DATE,
    FOREIGN KEY (van_email) REFERENCES vans(email) ON DELETE CASCADE
);