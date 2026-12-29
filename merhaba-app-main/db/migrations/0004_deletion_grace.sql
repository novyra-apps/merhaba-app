-- Account deletion grace period: a deleted account is kept (unusable) until the grace ends, and signing in again restores it.
ALTER TABLE users DROP CONSTRAINT users_account_status_check;
ALTER TABLE users ADD CONSTRAINT users_account_status_check CHECK (account_status IN ('active','suspended','banned','deleted','pending_deletion'));
ALTER TABLE users ADD COLUMN deletion_requested_at timestamptz;
CREATE INDEX users_pending_deletion_idx ON users (deletion_requested_at) WHERE account_status = 'pending_deletion';
