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
-- STEP 2 - GIVE IT THE TWO IDS. EITHER WAY WORKS.
--
-- The easy way, without editing anything - pass them on the command line:
--
--   -v PARENT_ID=7 -v DRIVER_USER_ID=8
--
-- Or edit the two lines further down that read:
--
--   \set PARENT_ID 6
--   \set DRIVER_USER_ID 3
--
-- and put your own ids there.
--
-- Anything passed with -v always wins. The ids written in the file are only
-- used for an id that -v did not give, so you can keep your usual ids in the
-- file and still override one of them for a one-off test.
--
-- Whichever way you choose, the script prints the two ids it is about to use
-- before it inserts anything, so you can see it took the right ones.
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
-- Reuse the seed route for this driver and the child for this parent on
-- that route. PostgreSQL allocates new IDs, leaving older families intact.
\set ON_ERROR_STOP on

-- --------------------------------------------------------------------------
-- The two ids.
--
-- Anything passed with -v on the command line WINS. The values written here
-- are only used when that id was not passed at all.
--
-- psql's :{?NAME} asks "was this variable set?", so each \set below runs only
-- when the answer is no. Setting them unconditionally - which this file used to
-- do - overwrote the -v values and made -v look broken.
-- --------------------------------------------------------------------------

-- >>> THE IDS USED WHEN -v IS NOT GIVEN <<<
\if :{?PARENT_ID}
\else
\set PARENT_ID 6
\endif

\if :{?DRIVER_USER_ID}
\else
\set DRIVER_USER_ID 3
\endif

\echo 'Seeding for PARENT_ID' :PARENT_ID 'and DRIVER_USER_ID' :DRIVER_USER_ID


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
BEGIN;

-- Reuse existing profiles, vehicles and active prices, including the original
-- seed records. A failed lookup rolls back the whole seed on disconnect.
INSERT INTO drivers (user_id, license_number, verification_status, created_at)
SELECT :DRIVER_USER_ID, 'SEED-LICENCE-' || :DRIVER_USER_ID, 'VERIFIED', now()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE user_id = :DRIVER_USER_ID);

SELECT id AS driver_id FROM drivers WHERE user_id = :DRIVER_USER_ID \gset

INSERT INTO vehicles (driver_id, plate_number, vehicle_type, seat_capacity, available_seats, created_at)
SELECT :driver_id, 'SEED-' || :driver_id, 'VAN', 14, 10, now()
WHERE NOT EXISTS (SELECT 1 FROM vehicles WHERE driver_id = :driver_id);

INSERT INTO driver_pricing (driver_id, price_per_km, effective_from, is_active, created_at)
SELECT :driver_id, 1200.00, DATE '2026-01-01', true, now()
WHERE NOT EXISTS (SELECT 1 FROM driver_pricing WHERE driver_id = :driver_id AND is_active);

INSERT INTO routes (name, driver_id, vehicle_id, school, school_latitude, school_longitude,
                    is_active, total_distance_km, estimated_duration_minutes, created_at, updated_at)
SELECT 'Seed morning route', :driver_id, v.id, 'Visakha Vidyalaya', 6.9846565828, 79.8612,
       true, 6.40, 25, now(), now()
FROM vehicles v
WHERE v.driver_id = :driver_id AND NOT EXISTS (
    SELECT 1 FROM routes WHERE driver_id = :driver_id AND name = 'Seed morning route' AND is_active
);

SELECT id AS route_id FROM routes
WHERE driver_id = :driver_id AND name = 'Seed morning route' AND is_active \gset

-- The pickup is 6.40 km south of the school. Insert the child and pickup
-- together only if this parent has no matching seed child on this route.
WITH new_child AS (
    INSERT INTO students (full_name, school, grade, pickup_latitude, pickup_longitude,
                          pickup_address, dropoff_latitude, dropoff_longitude, dropoff_address,
                          parent_id, created_at)
    SELECT 'Sanuli Perera', 'Visakha Vidyalaya', '6', 6.9271, 79.8612,
           '42 Seed Lane, Colombo', 6.9846565828, 79.8612, 'Visakha Vidyalaya, Colombo',
           :PARENT_ID, now()
    WHERE NOT EXISTS (
        SELECT 1 FROM students s JOIN route_stops rs ON rs.student_id = s.id
        WHERE s.parent_id = :PARENT_ID AND s.full_name = 'Sanuli Perera'
          AND s.pickup_address = '42 Seed Lane, Colombo'
          AND rs.route_id = :route_id AND rs.stop_type = 'PICKUP' AND rs.is_active
    )
    RETURNING id
)
INSERT INTO route_stops (route_id, student_id, stop_type, latitude, longitude, address,
                         stop_order, is_active, created_at)
SELECT :route_id, id, 'PICKUP', 6.9271, 79.8612, '42 Seed Lane, Colombo',
       (SELECT coalesce(max(stop_order), 0) + 1 FROM route_stops WHERE route_id = :route_id),
       true, now()
FROM new_child;

SELECT s.id AS student_id, s.full_name, s.parent_id, d.user_id AS driver_user_id,
       rs.route_id, rs.stop_type, dp.price_per_km
FROM students s
JOIN route_stops rs ON rs.student_id = s.id
JOIN routes r ON r.id = rs.route_id
JOIN drivers d ON d.id = r.driver_id
JOIN driver_pricing dp ON dp.driver_id = d.id AND dp.is_active
WHERE s.parent_id = :PARENT_ID AND d.user_id = :DRIVER_USER_ID
  AND rs.route_id = :route_id AND rs.stop_type = 'PICKUP' AND rs.is_active;

COMMIT;
