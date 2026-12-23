-- ===========================================================================
-- dev-seed.sql - one complete working example for manual testing
-- ===========================================================================
--
-- WHAT THIS DOES
-- It inserts everything the Payment module needs in order to bill one child:
-- a driver, that driver's vehicle, a child, an active route, the pickup stop
-- that joins the child to the route, and the driver's price per kilometre.
--
-- With this in place you can create an invoice and pay it through the API.
-- The child's home and the school are 6.40 km apart, and the price is
-- LKR 1,200 per km, so the monthly fee for both trips comes to LKR 7,680.
--
--
-- STEP 1 - REGISTER THE PARENT FIRST. DO NOT INSERT ONE BY HAND.
-- This file does NOT create the parent account, and that is deliberate.
-- A parent signs in with a password, and passwords must be hashed by the
-- application (BCrypt) before they are stored. A password typed into SQL by
-- hand would be stored wrongly and the parent could never log in - and
-- putting a real password in a file that lives in a git repository would be
-- unsafe in any case.
--
-- So register the parent through the API first:
--
--   POST http://localhost:8080/api/auth/register
--   Content-Type: application/json
--
--   {
--     "fullName": "Test Parent",
--     "email":    "parent@example.com",
--     "password": "choose-one-here",
--     "role":     "PARENT"
--   }
--
-- Then find the id that was given to that account:
--
--   SELECT id, email, role FROM users WHERE email = 'parent@example.com';
--
--
-- STEP 2 - PUT THAT ID IN THE PLACEHOLDER BELOW.
-- The placeholder is the line a few lines down that reads:
--
--   \set PARENT_ID 0
--
-- Replace the 0 with the real id, for example:
--
--   \set PARENT_ID 7
--
-- Or leave the line alone and pass the id on the command line instead:
--
--   -v PARENT_ID=7
--
-- If you forget, the script stops with a "foreign key violation" on the
-- students insert, because there is no user with id 0. That is a loud,
-- harmless failure - nothing is half-inserted.
--
--
-- STEP 3 - RUN IT.
-- psql is not on the PATH on this machine, so give the full path:
--
--   & "D:\PostgreSQL\17\bin\psql.exe" -U postgres -d novasys_db -f dev-seed.sql
--
-- or, passing the parent id without editing the file:
--
--   & "D:\PostgreSQL\17\bin\psql.exe" -U postgres -d novasys_db -v PARENT_ID=7 -f dev-seed.sql
--
-- Start the application at least once before running this, so that Hibernate
-- has created the tables.
--
--
-- SAFE TO RUN TWICE
-- Every row has a fixed id and every insert ends with ON CONFLICT DO NOTHING,
-- so running the file again changes nothing and reports no error. The ids are
-- deliberately high (900001 and up) so they can never collide with ids the
-- application generates for itself.
--
-- The driver account created here CANNOT LOG IN. Its password column holds a
-- placeholder that is not a valid BCrypt hash, so every sign-in attempt fails.
-- If you need a driver who can log in, register one through the API as above
-- with "role": "DRIVER".
-- ===========================================================================

\set ON_ERROR_STOP on

-- >>> REPLACE THE 0 BELOW WITH THE REAL PARENT ID <<<
\set PARENT_ID 0


-- --------------------------------------------------------------------------
-- 1. The driver's login account. Cannot sign in; see the note above.
-- --------------------------------------------------------------------------
INSERT INTO users (id, email, password, full_name, phone, role, email_verified, created_at, updated_at)
VALUES (900001,
        'seed.driver@example.com',
        'LOCKED-NOT-A-BCRYPT-HASH-REGISTER-VIA-API-INSTEAD',
        'Ruwan Jayasinghe',
        '+94770000001',
        'DRIVER',
        true,
        now(),
        now())
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 2. The driver profile.
-- --------------------------------------------------------------------------
INSERT INTO drivers (id, user_id, license_number, verification_status, created_at)
VALUES (900001, 900001, 'SEED-LICENCE-0001', 'VERIFIED', now())
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 3. The driver's van.
-- --------------------------------------------------------------------------
INSERT INTO vehicles (id, driver_id, plate_number, vehicle_type, seat_capacity, available_seats, created_at)
VALUES (900001, 900001, 'SEED-1234', 'VAN', 14, 10, now())
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 4. The child. parent_id is the id you set at the top of this file.
--
--    The pickup point and the school share the same longitude. Along a single
--    line of longitude the distance works out as exactly
--    earth_radius x change_in_latitude, so these two points are 6400 m apart:
--
--      pickup   6.9271000000 N, 79.8612 E
--      school   6.9846565828 N, 79.8612 E   (+0.0575565828 degrees = 6400 m)
-- --------------------------------------------------------------------------
INSERT INTO students (id, full_name, school, grade,
                      pickup_latitude, pickup_longitude, pickup_address,
                      dropoff_latitude, dropoff_longitude, dropoff_address,
                      parent_id, created_at)
VALUES (900001,
        'Sanuli Perera',
        'Visakha Vidyalaya',
        '6',
        6.9271000000, 79.8612000000, '42 Seed Lane, Colombo',
        6.9846565828, 79.8612000000, 'Visakha Vidyalaya, Colombo',
        :PARENT_ID,
        now())
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 5. The active route. Its school coordinates are the 6.4 km point.
-- --------------------------------------------------------------------------
INSERT INTO routes (id, name, driver_id, vehicle_id, school,
                    school_latitude, school_longitude, is_active,
                    total_distance_km, estimated_duration_minutes,
                    created_at, updated_at)
VALUES (900001,
        'Seed morning route',
        900001,
        900001,
        'Visakha Vidyalaya',
        6.9846565828, 79.8612000000,
        true,
        6.40, 25,
        now(), now())
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 6. The active PICKUP stop. This is what joins the child to the driver:
--    Student -> RouteStop -> Route -> Route.driver
-- --------------------------------------------------------------------------
INSERT INTO route_stops (id, route_id, student_id, stop_type,
                         latitude, longitude, address,
                         stop_order, is_active, created_at)
VALUES (900001,
        900001,
        900001,
        'PICKUP',
        6.9271000000, 79.8612000000, '42 Seed Lane, Colombo',
        1,
        true,
        now())
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 7. The driver's price per kilometre. The driver sets this themselves in the
--    app; 1200 is the default shown on the pricing screen.
-- --------------------------------------------------------------------------
INSERT INTO driver_pricing (id, driver_id, price_per_km, effective_from, is_active, created_at)
VALUES (900001, 900001, 1200.00, DATE '2026-01-01', true, now())
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- Show what is now in place, so you can check it worked.
-- --------------------------------------------------------------------------
SELECT s.full_name                AS child,
       du.full_name               AS driver,
       r.school                   AS school,
       dp.price_per_km            AS price_per_km,
       rs.stop_type               AS stop_type,
       rs.is_active               AS stop_active,
       r.is_active                AS route_active,
       s.parent_id                AS parent_id
FROM students s
         JOIN route_stops rs    ON rs.student_id = s.id
         JOIN routes r          ON r.id = rs.route_id
         JOIN drivers d         ON d.id = r.driver_id
         JOIN users du          ON du.id = d.user_id
         JOIN driver_pricing dp ON dp.driver_id = d.id AND dp.is_active
WHERE s.id = 900001;
