-- Demo accounts loaded on every start (the database is in-memory). Ids are generated: 1, 2, 3, 4.
INSERT INTO account (owner_name, currency, balance, created_at) VALUES ('Anna Kovacs', 'EUR', 1000.00, CURRENT_TIMESTAMP);
INSERT INTO account (owner_name, currency, balance, created_at) VALUES ('Bela Nagy', 'EUR', 500.00, CURRENT_TIMESTAMP);
INSERT INTO account (owner_name, currency, balance, created_at) VALUES ('Csilla Szabo', 'HUF', 250000.00, CURRENT_TIMESTAMP);
INSERT INTO account (owner_name, currency, balance, created_at) VALUES ('David Smith', 'USD', 0.00, CURRENT_TIMESTAMP);
