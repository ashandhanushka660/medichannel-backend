ALTER TABLE appointments
    ADD COLUMN follow_up_for_id UUID,
    ADD CONSTRAINT fk_appointments_follow_up_for
        FOREIGN KEY (follow_up_for_id) REFERENCES appointments(id);

CREATE INDEX idx_appointments_follow_up_for
    ON appointments(follow_up_for_id)
    WHERE follow_up_for_id IS NOT NULL;

CREATE TABLE refund_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id UUID NOT NULL,
    amount NUMERIC(10, 2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reason VARCHAR(120) NOT NULL,
    requested_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMPTZ,
    processed_by UUID,
    CONSTRAINT fk_refund_requests_appointment
        FOREIGN KEY (appointment_id) REFERENCES appointments(id),
    CONSTRAINT fk_refund_requests_processed_by
        FOREIGN KEY (processed_by) REFERENCES users(id),
    CONSTRAINT chk_refund_requests_amount CHECK (amount > 0),
    CONSTRAINT chk_refund_requests_status
        CHECK (status IN ('PENDING', 'COMPLETED')),
    CONSTRAINT chk_refund_requests_processing
        CHECK (
            (status = 'PENDING' AND processed_at IS NULL AND processed_by IS NULL)
            OR (status = 'COMPLETED' AND processed_at IS NOT NULL AND processed_by IS NOT NULL)
        )
);

CREATE UNIQUE INDEX uq_refund_requests_pending_appointment
    ON refund_requests(appointment_id)
    WHERE status = 'PENDING';

CREATE INDEX idx_refund_requests_status_requested_at
    ON refund_requests(status, requested_at);

CREATE OR REPLACE FUNCTION enforce_booking_cancellation_rules()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP <> 'UPDATE' THEN
        RETURN NEW;
    END IF;

    IF NEW.status IS DISTINCT FROM 'CANCELLED'
       OR OLD.status = 'CANCELLED' THEN
        RETURN NEW;
    END IF;

    IF NEW.cancellation_reason_encrypted IS NULL
       OR btrim(NEW.cancellation_reason_encrypted) = '' THEN
        RAISE EXCEPTION 'Cancellation reason is required.'
            USING ERRCODE = '23514';
    END IF;

    IF NEW.cancellation_reason_encrypted LIKE 'STAFF:%'
       OR NEW.cancellation_reason_encrypted LIKE 'SYSTEM:%' THEN
        RETURN NEW;
    END IF;

    IF OLD.status <> 'BOOKED' THEN
        RAISE EXCEPTION
            'Only booked appointments can be cancelled by patients.'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION assign_appointment_number()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    session_capacity INTEGER;
    active_count INTEGER;
    allocated_number INTEGER;
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.session_id IS NOT DISTINCT FROM OLD.session_id THEN
        RETURN NEW;
    END IF;

    SELECT max_appointments
      INTO session_capacity
      FROM doctor_sessions
     WHERE id = NEW.session_id
       AND status = 'OPEN'
       FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION
            'Session does not exist or is not open'
            USING ERRCODE = '23514';
    END IF;

    SELECT COUNT(*)
      INTO active_count
      FROM appointments
     WHERE session_id = NEW.session_id
       AND status IN ('BOOKED', 'CHECKED_IN', 'ARRIVED', 'IN_CONSULTATION');

    IF active_count >= session_capacity THEN
        RAISE EXCEPTION
            'Session does not have any remaining capacity'
            USING ERRCODE = '23514';
    END IF;

    UPDATE doctor_sessions
       SET last_appointment_number = last_appointment_number + 1
     WHERE id = NEW.session_id
    RETURNING last_appointment_number
      INTO allocated_number;

    IF NOT FOUND THEN
        RAISE EXCEPTION
            'Appointment number could not be allocated'
            USING ERRCODE = '23514';
    END IF;

    NEW.appointment_number := allocated_number;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_assign_appointment_number ON appointments;

CREATE TRIGGER trg_assign_appointment_number
BEFORE INSERT OR UPDATE OF session_id
ON appointments
FOR EACH ROW
EXECUTE FUNCTION assign_appointment_number();
