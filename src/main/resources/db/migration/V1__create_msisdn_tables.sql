-- ============================================================
-- V1: MSISDN Range Management Schema
-- ============================================================

-- Enable UUID generation
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ============================================================
-- 1. msisdn_range: stores range definitions
-- ============================================================
CREATE TABLE msisdn_range (
    id                      UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    block_name              VARCHAR(255) NOT NULL,
    national_destination_code INT NOT NULL,
    start_subscriber_number BIGINT NOT NULL,
    end_subscriber_number   BIGINT NOT NULL,
    status                  VARCHAR(20) NOT NULL DEFAULT 'LOADING',
    progress_position       BIGINT DEFAULT 0,
    total_count             BIGINT NOT NULL DEFAULT 0,
    created_count           BIGINT NOT NULL DEFAULT 0,
    created_at              TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at              TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    duration                BIGINT DEFAULT NULL,

    CONSTRAINT chk_range_status CHECK (status IN ('LOADING', 'DONE', 'FAILED')),
    CONSTRAINT chk_range_order CHECK (start_subscriber_number < end_subscriber_number)
);

-- Composite index for overlap detection (critical for performance)
CREATE INDEX idx_range_start_end ON msisdn_range(start_subscriber_number, end_subscriber_number);

-- Composite index for keyset (cursor-based) pagination
CREATE INDEX idx_range_created_at_id ON msisdn_range(created_at, id);

-- ============================================================
-- 2. phone_number: generated MSISDN numbers
-- ============================================================
CREATE TABLE phone_number (
    id        UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    msisdn    VARCHAR(20) NOT NULL,
    status    VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    range_id  UUID NOT NULL REFERENCES msisdn_range(id),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),

    CONSTRAINT chk_phone_status CHECK (
        status IN ('AVAILABLE', 'RESERVED', 'ACTIVATED', 'BLOCKED', 'RECYCLED')
    )
);

-- Unique index on msisdn (zero duplicates guarantee)
CREATE UNIQUE INDEX idx_phone_number_msisdn ON phone_number(msisdn);

-- Index for range-based lookups
CREATE INDEX idx_phone_number_range ON phone_number(range_id);

-- ============================================================
-- 3. number_history: audit trail
-- ============================================================
CREATE TABLE number_history (
    id        UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    msisdn    VARCHAR(20) NOT NULL,
    action    VARCHAR(30) NOT NULL,
    timestamp TIMESTAMP WITH TIME ZONE DEFAULT NOW(),

    CONSTRAINT chk_history_action CHECK (
        action IN ('CREATED', 'RESERVED', 'ACTIVATED', 'BLOCKED', 'RECYCLED', 'RELEASED')
    )
);

-- Index for history lookups by msisdn
CREATE INDEX idx_history_msisdn ON number_history(msisdn);
