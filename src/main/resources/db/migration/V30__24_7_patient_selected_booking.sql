CREATE TABLE doctor_availability_blocks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    doctor_id UUID NOT NULL REFERENCES doctors(id) ON DELETE RESTRICT,
    start_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    end_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_doctor_availability_block_range
        CHECK (end_at > start_at)
);

CREATE INDEX idx_doctor_availability_blocks_doctor_range
    ON doctor_availability_blocks(doctor_id, start_at, end_at)
    WHERE active = TRUE;

CREATE OR REPLACE FUNCTION prevent_session_overlap()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    new_start TIMESTAMP WITHOUT TIME ZONE;
    new_end TIMESTAMP WITHOUT TIME ZONE;
    daily_capacity BIGINT;
BEGIN
    IF NEW.status <> 'CANCELLED' THEN
        PERFORM pg_advisory_xact_lock(
            hashtextextended(
                'medichannel:doctor:' || NEW.doctor_id::text,
                0
            )
        );

        new_start := NEW.session_date + NEW.start_time;
        new_end := NEW.session_date + NEW.end_time;
        IF NEW.end_time <= NEW.start_time THEN
            new_end := new_end + INTERVAL '1 day';
        END IF;

        SELECT COALESCE(SUM(existing.max_appointments), 0)
        INTO daily_capacity
        FROM doctor_sessions existing
        WHERE existing.doctor_id = NEW.doctor_id
          AND existing.session_date = NEW.session_date
          AND existing.status <> 'CANCELLED'
          AND existing.id IS DISTINCT FROM NEW.id;

        IF daily_capacity + NEW.max_appointments > 60 THEN
            RAISE EXCEPTION
                'The doctor cannot have more than 60 appointments on one day'
                USING ERRCODE = '23514';
        END IF;

        IF EXISTS (
            SELECT 1
            FROM doctor_availability_blocks block
            WHERE block.doctor_id = NEW.doctor_id
              AND block.active = TRUE
              AND block.start_at < new_end
              AND block.end_at > new_start
        ) THEN
            RAISE EXCEPTION
                'Doctor is unavailable during this time'
                USING ERRCODE = '23514';
        END IF;

        IF EXISTS (
            SELECT 1
            FROM doctor_sessions existing
            WHERE existing.doctor_id = NEW.doctor_id
              AND existing.id IS DISTINCT FROM NEW.id
              AND existing.status <> 'CANCELLED'
              AND existing.session_date BETWEEN NEW.session_date - 1
                  AND NEW.session_date + 1
              AND existing.session_date + existing.start_time < new_end
              AND existing.session_date + existing.end_time
                    + CASE
                        WHEN existing.end_time <= existing.start_time
                            THEN INTERVAL '1 day'
                        ELSE INTERVAL '0 day'
                      END > new_start
        ) THEN
            RAISE EXCEPTION
                'Doctor already has an overlapping session'
                USING ERRCODE = '23P01';
        END IF;

        IF NEW.room_id IS NOT NULL THEN
            PERFORM pg_advisory_xact_lock(
                hashtextextended(
                    'medichannel:room:' || NEW.room_id::text,
                    0
                )
            );

            IF EXISTS (
                SELECT 1
                FROM doctor_sessions existing
                WHERE existing.room_id = NEW.room_id
                  AND existing.id IS DISTINCT FROM NEW.id
                  AND existing.status <> 'CANCELLED'
                  AND existing.session_date BETWEEN NEW.session_date - 1
                      AND NEW.session_date + 1
                  AND existing.session_date + existing.start_time < new_end
                  AND existing.session_date + existing.end_time
                        + CASE
                            WHEN existing.end_time <= existing.start_time
                                THEN INTERVAL '1 day'
                            ELSE INTERVAL '0 day'
                          END > new_start
            ) THEN
                RAISE EXCEPTION
                    'Room is already assigned to an overlapping session'
                    USING ERRCODE = '23P01';
            END IF;
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION prevent_doctor_availability_block_conflict()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.active = TRUE THEN
        PERFORM pg_advisory_xact_lock(
            hashtextextended(
                'medichannel:doctor:' || NEW.doctor_id::text,
                0
            )
        );

        IF EXISTS (
            SELECT 1
            FROM doctor_availability_blocks existing
            WHERE existing.doctor_id = NEW.doctor_id
              AND existing.active = TRUE
              AND existing.id IS DISTINCT FROM NEW.id
              AND existing.start_at < NEW.end_at
              AND existing.end_at > NEW.start_at
        ) THEN
            RAISE EXCEPTION
                'Doctor already has an overlapping unavailable time'
                USING ERRCODE = '23P01';
        END IF;

        IF EXISTS (
            SELECT 1
            FROM doctor_sessions session
            WHERE session.doctor_id = NEW.doctor_id
              AND session.status <> 'CANCELLED'
              AND session.session_date BETWEEN DATE(NEW.start_at) - 1
                  AND DATE(NEW.end_at) + 1
              AND session.session_date + session.start_time < NEW.end_at
              AND session.session_date + session.end_time
                    + CASE
                        WHEN session.end_time <= session.start_time
                            THEN INTERVAL '1 day'
                        ELSE INTERVAL '0 day'
                      END > NEW.start_at
        ) THEN
            RAISE EXCEPTION
                'A scheduled session overlaps this unavailable time'
                USING ERRCODE = '23514';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_prevent_doctor_availability_block_conflict
BEFORE INSERT OR UPDATE
ON doctor_availability_blocks
FOR EACH ROW
EXECUTE FUNCTION prevent_doctor_availability_block_conflict();
