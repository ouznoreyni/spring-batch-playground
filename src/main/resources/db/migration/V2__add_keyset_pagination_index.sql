-- Composite index for keyset (cursor-based) pagination on msisdn_range
CREATE INDEX idx_range_created_at_id ON msisdn_range(created_at, id);
