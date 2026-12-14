-- V3__add_interaction_mode.sql
-- Persist caregiver interaction mode (TEXT_ONLY, TEXT_AND_AUDIO, AUDIO_ONLY)

ALTER TABLE conversations
    ADD COLUMN IF NOT EXISTS interaction_mode VARCHAR(20) NOT NULL DEFAULT 'TEXT_AND_AUDIO';

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_conversations_interaction_mode') THEN
        ALTER TABLE conversations
            ADD CONSTRAINT chk_conversations_interaction_mode
            CHECK (interaction_mode IN ('TEXT_ONLY', 'TEXT_AND_AUDIO', 'AUDIO_ONLY'));
    END IF;
END $$;
