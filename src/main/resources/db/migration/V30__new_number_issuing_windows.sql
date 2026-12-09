-- =============================================
-- MEDICHANNEL
-- V30: Updated number-issuing windows
-- =============================================

-- Published windows change to:
--   Morning 07:00-11:30
--   Evening 12:30-15:00
-- The 11:30-12:30 break remains no-number time.
--
-- Retime only future, non-cancelled rows in the old exact windows.
-- Past and cancelled rows remain part of the hospital audit history.

DO $$
DECLARE
    invalid_rows INTEGER;
BEGIN
    WITH proposed AS (
        SELECT
            id,
            doctor_id,
            room_id,
            session_date,
            CASE WHEN start_time = TIME '13:00'
                 THEN TIME '12:30' ELSE start_time END AS new_start,
            CASE WHEN start_time = TIME '07:00'
                 THEN TIME '11:30'
                 WHEN start_time = TIME '13:00'
                 THEN TIME '15:00' ELSE end_time END AS new_end
        FROM doctor_sessions
        WHERE session_date >= (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Colombo')::date
          AND status <> 'CANCELLED'
          AND (
                (start_time = TIME '07:00' AND end_time = TIME '11:00')
             OR (start_time = TIME '13:00' AND end_time = TIME '15:00')
          )
    )
    SELECT COUNT(*) INTO invalid_rows
    FROM proposed p
    INNER JOIN doctor_sessions other
      ON other.id <> p.id
     AND other.status <> 'CANCELLED'
     AND other.session_date = p.session_date
     AND (
            other.doctor_id = p.doctor_id
         OR (p.room_id IS NOT NULL AND other.room_id = p.room_id)
     )
     AND (other.session_date + other.start_time) < (p.session_date + p.new_end)
     AND (other.session_date + other.end_time) > (p.session_date + p.new_start);

    IF invalid_rows > 0 THEN
        RAISE EXCEPTION
            'V30 cannot retime future sessions without a doctor or room overlap';
    END IF;
END $$;

UPDATE doctor_sessions
SET start_time = CASE WHEN start_time = TIME '13:00'
                      THEN TIME '12:30' ELSE start_time END,
    end_time = CASE WHEN start_time = TIME '07:00'
                    THEN TIME '11:30'
                    WHEN start_time = TIME '13:00'
                    THEN TIME '15:00' ELSE end_time END,
    delay_minutes = 0
WHERE session_date >= (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Colombo')::date
  AND status <> 'CANCELLED'
  AND (
        (start_time = TIME '07:00' AND end_time = TIME '11:00')
     OR (start_time = TIME '13:00' AND end_time = TIME '15:00')
  );
