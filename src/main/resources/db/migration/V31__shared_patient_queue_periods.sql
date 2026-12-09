CREATE OR REPLACE FUNCTION assign_appointment_number()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    session_capacity INTEGER;
    last_number INTEGER;
    allocated_number INTEGER;
BEGIN
    SELECT max_appointments, last_appointment_number
      INTO session_capacity, last_number
      FROM doctor_sessions
     WHERE id = NEW.session_id
       AND status IN ('OPEN', 'IN_PROGRESS')
       FOR UPDATE;

    IF NOT FOUND OR last_number >= session_capacity THEN
        RAISE EXCEPTION
            'Session does not exist, is not accepting numbers, or is fully booked'
            USING ERRCODE = '23514';
    END IF;

    UPDATE doctor_sessions
       SET last_appointment_number = last_appointment_number + 1
     WHERE id = NEW.session_id
       AND last_appointment_number < max_appointments
    RETURNING last_appointment_number
      INTO allocated_number;

    IF NOT FOUND THEN
        RAISE EXCEPTION
            'Session does not exist, is not accepting numbers, or is fully booked'
            USING ERRCODE = '23514';
    END IF;

    NEW.appointment_number := allocated_number;
    RETURN NEW;
END;
$$;
