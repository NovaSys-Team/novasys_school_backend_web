-- ===========================================================================
-- dev-seed.sql - one complete working example for manual testing
-- ===========================================================================
--
-- WHAT THIS DOES
-- It inserts everything the Payment module needs in order to bill one child:
-- a driver profile, that driver's vehicle, a child, an active route, the
-- pickup stop that joins the child to the route, and the driver's price per
-- kilometre.
--
-- With this in place you can create an invoice and pay it through the API.
-- The child's home and the school are 6.40 km apart, and the price is
-- LKR 1,200 per km, so the monthly fee for both trips comes to LKR 7,680.
--
--
-- THIS FILE NEEDS TWO IDS, AND BOTH MUST BE REAL ACCOUNTS
--
--   PARENT_ID       the id of a PARENT account registered through the API
--   DRIVER_USER_ID  the id of a DRIVER account registered through the API
--
-- Why both must be registered through the API and not inserted here:
-- an account signs in with a password, and passwords must be hashed by the
-- application (BCrypt) before they are stored. A password typed into SQL by
-- hand would be stored wrongly and nobody could ever log in with it - and
-- putting a real password in a file that lives in a git repository would be
-- unsafe in any case. So this file never touches the "users" table. It only
-- adds the transport data around two accounts that already exist.
--
--
-- STEP 1 - REGISTER BOTH ACCOUNTS FIRST.
-- The exact commands are in LIVE_TEST.md, next to this file. In short, for
-- each account: ask for a code (POST /api/auth/send-code), read the 6-digit
-- code out of the backend's own console window, confirm it
-- (POST /api/auth/verify-code), then register (POST /api/auth/register) with
-- "role": "PARENT" for one and "role": "DRIVER" for the other.
--
-- Registering replies with the new account's id. You can also look both ids
-- up at any time:
--
--   SELECT id, email, role FROM users WHERE role IN ('PARENT', 'DRIVER');
--
--
-- STEP 2 - PUT THE TWO IDS IN THE PLACEHOLDERS BELOW.
-- A few lines down are the two lines that read:
--
--   \set PARENT_ID 0
--   \set DRIVER_USER_ID 0
--
-- Replace each 0 with the real id, for example:
--
--   \set PARENT_ID 7
--   \set DRIVER_USER_ID 8
--
-- Or leave both lines alone and pass the ids on the command line instead:
--
--   -v PARENT_ID=7 -v DRIVER_USER_ID=8
--
-- If you forget one, or swap the two around, the script stops straight away
-- with a plain-English message and inserts nothing. The checks below look at
-- each account's role, so a parent id given as the driver id is caught too.
--
--
-- STEP 3 - RUN IT.
-- psql is not on the PATH on this machine, so give the full path:
--
--   & "D:\PostgreSQL\17\bin\psql.exe" -U postgres -d novasys_db `
--       -v PARENT_ID=7 -v DRIVER_USER_ID=8 -f dev-seed.sql
--
-- Start the application at least once before running this, so that Hibernate
-- has created the tables.
--
--
-- SAFE TO RUN TWICE
-- Every row this file adds has a fixed id and every insert ends with
-- ON CONFLICT DO NOTHING, so running the file again changes nothing and
-- reports no error. The ids are deliberately high (900001 and up) so they can
-- never collide with ids the application generates for itself.
--
-- The one thing it will NOT do is move the seed data to a different driver.
-- If you run it once with driver A and then again with driver B, the rows
-- still belong to driver A. To start over, delete the seed rows first:
--
--   DELETE FROM route_stops    WHERE id = 900001;
--   DELETE FROM routes         WHERE id = 900001;
--   DELETE FROM driver_pricing WHERE id = 900001;
--   DELETE FROM students       WHERE id = 900001;
--   DELETE FROM vehicles       WHERE id = 900001;
--   DELETE FROM drivers        WHERE id = 900001;
--
-- (In that order, so no row is removed while another still points at it.)
-- ===========================================================================

\set ON_ERROR_STOP on

-- >>> REPLACE BOTH ZEROS WITH THE REAL IDS <<<
\set PARENT_ID 0
\set DRIVER_USER_ID 0


-- --------------------------------------------------------------------------
-- Check the two ids before inserting anything.
--
-- Each check asks the database one question and stops the script with a clear
-- message if the answer is no, so a wrong id can never leave half-finished
-- rows behind.
-- --------------------------------------------------------------------------
SELECT CASE WHEN EXISTS (SELECT 1 FROM users WHERE id = :PARENT_ID AND role = 'PARENT')
            THEN 'yes' ELSE 'no' END AS parent_ok \gset

\if :parent_ok
\else
\echo ''
\echo 'STOP: PARENT_ID is not the id of a PARENT account.'
\echo '      Register a parent through the API first (see LIVE_TEST.md),'
\echo '      then run this file again with -v PARENT_ID=<that id>.'
\echo '      Nothing was inserted.'
\echo ''
\quit
\endif

SELECT CASE WHEN EXISTS (SELECT 1 FROM users WHERE id = :DRIVER_USER_ID AND role = 'DRIVER')
            THEN 'yes' ELSE 'no' END AS driver_ok \gset

\if :driver_ok
\else
\echo ''
\echo 'STOP: DRIVER_USER_ID is not the id of a DRIVER account.'
\echo '      It must be the id in the "users" table of a driver registered'
\echo '      through the API - not a parent id, and not the id in the'
\echo '      "drivers" table. Nothing was inserted.'
\echo ''
\quit
\endif


-- --------------------------------------------------------------------------
-- 1. The driver profile for that real driver account.
--
--    "users" holds the login; "drivers" holds the driving side of it (licence,
--    verification). Registering only creates the login, so the profile is
--    added here.
--
--    The WHERE NOT EXISTS keeps it to one profile per account. If the driver
--    already has one - made by a teammate's screen, or by an earlier run of
--    this file - nothing is inserted and that existing profile is used. Two
--    profiles for one account would break every driver screen, because the
--    code expects to find exactly one.
-- --------------------------------------------------------------------------
INSERT INTO drivers (id, user_id, license_number, verification_status, created_at)
SELECT 900001, :DRIVER_USER_ID, 'SEED-LICENCE-0001', 'VERIFIED', now()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE user_id = :DRIVER_USER_ID)
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 2. The driver's van.
--
--    From here on, every insert finds the driver by looking up the account id,
--    so it works whether the profile was just created above or was already
--    there.
-- --------------------------------------------------------------------------
INSERT INTO vehicles (id, driver_id, plate_number, vehicle_type, seat_capacity, available_seats, created_at)
SELECT 900001, d.id, 'SEED-1234', 'VAN', 14, 10, now()
FROM drivers d
WHERE d.user_id = :DRIVER_USER_ID
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 3. The child. parent_id is the real parent account.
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
-- 4. The active route, driven by that driver in that van. Its school
--    coordinates are the 6.4 km point.
-- --------------------------------------------------------------------------
INSERT INTO routes (id, name, driver_id, vehicle_id, school,
                    school_latitude, school_longitude, is_active,
                    total_distance_km, estimated_duration_minutes,
                    created_at, updated_at)
SELECT 900001,
       'Seed morning route',
       d.id,
       v.id,
       'Visakha Vidyalaya',
       6.9846565828, 79.8612000000,
       true,
       6.40, 25,
       now(), now()
FROM drivers d
         JOIN vehicles v ON v.driver_id = d.id
WHERE d.user_id = :DRIVER_USER_ID
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- 5. The active PICKUP stop. This is what joins the child to the driver:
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
-- 6. The driver's price per kilometre. The driver sets this themselves in the
--    app; 1200 is the default shown on the pricing screen.
--
--    effective_from only records when the price started. The fee calculation
--    uses the one active price, so any past date is fine here.
-- --------------------------------------------------------------------------
INSERT INTO driver_pricing (id, driver_id, price_per_km, effective_from, is_active, created_at)
SELECT 900001, d.id, 1200.00, DATE '2026-01-01', true, now()
FROM drivers d
WHERE d.user_id = :DRIVER_USER_ID
ON CONFLICT DO NOTHING;


-- --------------------------------------------------------------------------
-- Show what is now in place, so you can check it worked.
--
-- One row means everything is joined up. No rows means a link is missing.
-- --------------------------------------------------------------------------
SELECT s.full_name                AS child,
       pu.email                   AS parent_login,
       du.email                   AS driver_login,
       r.school                   AS school,
       dp.price_per_km            AS price_per_km,
       rs.stop_type               AS stop_type,
       rs.is_active               AS stop_active,
       r.is_active                AS route_active
FROM students s
         JOIN users pu          ON pu.id = s.parent_id
         JOIN route_stops rs    ON rs.student_id = s.id
         JOIN routes r          ON r.id = rs.route_id
         JOIN drivers d         ON d.id = r.driver_id
         JOIN users du          ON du.id = d.user_id
         JOIN driver_pricing dp ON dp.driver_id = d.id AND dp.is_active
WHERE s.id = 900001;
