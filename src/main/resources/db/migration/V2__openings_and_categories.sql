ALTER TABLE transfer ADD COLUMN category VARCHAR(20) NOT NULL DEFAULT 'OTHER'
    CHECK (category IN ('OTHER','FOOD','TRANSPORT','HOME','LEISURE'));

CREATE TABLE account_opening (
    account_id BIGINT PRIMARY KEY REFERENCES account(id) ON DELETE CASCADE,
    amount NUMERIC(19,2) NOT NULL CHECK (amount >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    reconstructed BOOLEAN NOT NULL DEFAULT FALSE
);

-- Reverse completed movements to recover the original deposit on existing accounts.
INSERT INTO account_opening (account_id, amount, created_at, reconstructed)
SELECT a.id, a.balance
    + COALESCE((SELECT SUM(amount) FROM transfer WHERE source_account_id=a.id AND status='COMPLETED'),0)
    - COALESCE((SELECT SUM(amount) FROM transfer WHERE target_account_id=a.id AND status='COMPLETED'),0),
    a.created_at, TRUE
FROM account a;

CREATE FUNCTION log_account_opening() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO account_opening (account_id, amount, created_at)
    VALUES (NEW.id, NEW.balance, NEW.created_at);
    RETURN NEW;
END;
$$;

CREATE TRIGGER account_opened AFTER INSERT ON account
FOR EACH ROW EXECUTE FUNCTION log_account_opening();
