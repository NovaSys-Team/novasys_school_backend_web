# Testing NovaSys Payments on a real Android phone

This is the full path from nothing to a parent paying a real invoice on a real
phone, with the driver seeing the money arrive. Follow the steps in order.
Every command is PowerShell, typed in the folder named at the top of the step.

Before you start, have these ready:

- PostgreSQL running, with the database `novasys_db`
- The phone plugged in by USB, with USB debugging turned on
- Two PowerShell windows: one for the backend, one for everything else

Two test accounts are created along the way:

| Who    | Email             | Password    |
|--------|-------------------|-------------|
| Parent | `parent@test.lk`  | `Test12345` |
| Driver | `driver@test.lk`  | `Test12345` |

---

## 1. Start the backend

In the **first** PowerShell window, in `novasys_school_backend`:

```powershell
.\mvnw.cmd spring-boot:run
```

Wait until the last lines say `Started NovasysSchoolBackendApplication`. Leave
this window open for the whole test — you will read messages out of it in the
next step, and closing it stops the server.

Check it is answering, from the **second** window:

```powershell
Invoke-RestMethod -Uri http://localhost:8080/api/auth/send-code `
  -Method Post -ContentType 'application/json' `
  -Body '{"email":"parent@test.lk"}'
```

A reply means the backend is up. (That call is also step 2, so it was not
wasted.)

---

## 2. Register a parent and a driver

Registering takes **three** calls per account, not one. The backend will not
create an account until the email address has been confirmed with a 6-digit
code. Do the parent first, all the way through, then the driver.

### 2a. Ask for a code

```powershell
Invoke-RestMethod -Uri http://localhost:8080/api/auth/send-code `
  -Method Post -ContentType 'application/json' `
  -Body '{"email":"parent@test.lk"}'
```

### 2b. Read the code

Look at the **first** window, the one running the backend. Because no email
account is configured on this machine, the backend prints the code instead of
emailing it. You are looking for a line like:

```
WARN ... [DEV ONLY - email not configured] Verification code for parent@test.lk: 418203 (valid 10 minutes)
```

`418203` is the code in that example. Yours will be different.

(If someone has set `NOVASYS_MAIL_USERNAME` and `NOVASYS_MAIL_PASSWORD` on this
machine, the code is really emailed and will not appear in the window. Check
the inbox instead.)

### 2c. Confirm the code

Put your own six digits in place of `418203`:

```powershell
Invoke-RestMethod -Uri http://localhost:8080/api/auth/verify-code `
  -Method Post -ContentType 'application/json' `
  -Body '{"email":"parent@test.lk","code":"418203"}'
```

The reply says `Email verified`. The code is now used up, and you have 30
minutes to finish the next call.

### 2d. Create the account

```powershell
Invoke-RestMethod -Uri http://localhost:8080/api/auth/register `
  -Method Post -ContentType 'application/json' `
  -Body '{"fullName":"Test Parent","email":"parent@test.lk","password":"Test12345","role":"PARENT"}'
```

### 2e. Now do the same four calls for the driver

Same shape, different email and role:

```powershell
Invoke-RestMethod -Uri http://localhost:8080/api/auth/send-code `
  -Method Post -ContentType 'application/json' `
  -Body '{"email":"driver@test.lk"}'

# read the new code out of the backend window, then:

Invoke-RestMethod -Uri http://localhost:8080/api/auth/verify-code `
  -Method Post -ContentType 'application/json' `
  -Body '{"email":"driver@test.lk","code":"PUT-THE-CODE-HERE"}'

Invoke-RestMethod -Uri http://localhost:8080/api/auth/register `
  -Method Post -ContentType 'application/json' `
  -Body '{"fullName":"Test Driver","email":"driver@test.lk","password":"Test12345","role":"DRIVER"}'
```

---

## 3. Log in as each one and find the two ids

Log in as the parent and keep the reply in a variable:

```powershell
$parent = Invoke-RestMethod -Uri http://localhost:8080/api/auth/login `
  -Method Post -ContentType 'application/json' `
  -Body '{"email":"parent@test.lk","password":"Test12345"}'

$parent.data.id
$parent.data.token
```

`$parent.data.id` is the **PARENT_ID** you need in step 4. Write it down.

Check the token really works by calling the parent's own endpoint with it:

```powershell
Invoke-RestMethod -Uri http://localhost:8080/api/parent/me `
  -Headers @{ Authorization = "Bearer $($parent.data.token)" }
```

This should come back with the parent's name and email. If it does, the token
and the security rules are both working.

Now the driver:

```powershell
$driver = Invoke-RestMethod -Uri http://localhost:8080/api/auth/login `
  -Method Post -ContentType 'application/json' `
  -Body '{"email":"driver@test.lk","password":"Test12345"}'

$driver.data.id
```

`$driver.data.id` is the **DRIVER_USER_ID** you need in step 4. Write it down
too.

Do not call `/api/parent/me` with the driver's token — that endpoint is for
parents only and will answer 403. The driver's own id is already in the login
reply above, which is all step 4 needs.

---

## 4. Put the test data in the database

`dev-seed.sql` adds the child, the van, the route and the price around those
two real accounts. It needs both ids from step 3. Put your own numbers in place
of `7` and `8`, in `novasys_school_backend`:

```powershell
& "D:\PostgreSQL\17\bin\psql.exe" -U postgres -d novasys_db `
    -v PARENT_ID=7 -v DRIVER_USER_ID=8 -f dev-seed.sql
```

It will ask for the `postgres` password.

When it works, the last thing it prints is one row showing the child, both
logins, the school and the price `1200.00`. That one row means the child is
properly joined to the driver.

If it prints `STOP: ...` instead, one of the two ids is wrong — check you have
not swapped them — and nothing was inserted. Fix the id and run it again; the
file is safe to run as many times as you like.

---

## 5. Let the phone reach your computer

Plug in the phone, then in `novasys_school_frontend`:

```powershell
adb devices
adb reverse tcp:8080 tcp:8080
```

**Why this is needed:** `localhost` on the phone means the phone itself, not
your computer, so without this the app would look for the backend inside the
phone and find nothing. `adb reverse` sends the phone's port 8080 back down the
USB cable to your computer's port 8080.

Run it again every time you unplug and replug the phone.

---

## 6. Run the app

In `novasys_school_frontend`:

```powershell
flutter run --dart-define=NOVA_API_BASE_URL=http://localhost:8080
```

The first build takes a few minutes. Leave this window open too — pressing `r`
in it reloads the app after a code change.

---

## 7. What to check in the app

**As the parent:**

1. Log in with `parent@test.lk` / `Test12345`.
2. Open **Payments**.
3. You should see one invoice for about **LKR 7,680**, for one child, Sanuli
   Perera. That number is the whole point of the test: 6.4 km x LKR 1,200 x
   both trips. The invoice is created by the backend the first time the
   Payments screen asks for it, so it is normal that it did not exist before.
4. Tap **Pay**, choose a card, and confirm.
5. The screen should show the payment going through and then a **receipt**
   with a reference number. The invoice should now show as paid.

Nothing real is charged. Every payment in the system is simulated and marked
as such in the database.

**As the driver:**

6. Log out, then log in with `driver@test.lk` / `Test12345`.
7. Open the driver's **Payments / Earnings** screen and choose the current
   month.
8. The LKR 7,680 the parent just paid should appear as earnings, with Sanuli
   Perera listed as paid. The service fee shown should be 5% of it, and the net
   amount the rest.

If the parent's payment shows up on the driver's screen, the whole chain works:
app, token, invoice, payment, earnings.

---

## 8. If something goes wrong

**401 Unauthorized**
The backend does not accept the token. Either the login failed, or the token
was not sent, or it has expired. Log in again and retry. On the phone, log out
and log back in.

**403 Forbidden**
The token is fine but belongs to the wrong kind of account — for example a
driver's token on a `/api/parent/...` endpoint. Check which account you are
logged in as.

**"Connection refused", "Connection error", "Failed host lookup", or the app
sits loading forever**
The app cannot reach the backend. Check, in this order: the backend window is
still running; `adb reverse tcp:8080 tcp:8080` has been run since the phone was
last plugged in; the app was started with the `--dart-define` line from step 6.

**The payments screen is empty, or says there is no active transport**
The backend found no child with transport for that parent. Almost always this
means `dev-seed.sql` was run with the wrong `PARENT_ID`, or was not run at all.
Log in again (step 3), check the id, and run step 4 again. To see what the
database actually has:

```powershell
& "D:\PostgreSQL\17\bin\psql.exe" -U postgres -d novasys_db `
    -c "SELECT id, full_name, parent_id FROM students WHERE id = 900001;"
```

**The driver screen shows no earnings**
Three things to check: the parent's payment really did confirm (the parent's
screen shows a receipt); the month selected on the driver screen is the current
one; and `dev-seed.sql` was run with the right `DRIVER_USER_ID`, so the route
belongs to the driver you are logged in as.

**Registering answers "Email already in use"**
The account is already there from an earlier run. Skip to step 3 and just log
in.

**Registering answers that the email is not verified, or the code is wrong**
The code has expired (10 minutes), was already used, or the 30-minute window
after confirming it has passed. Start that account again from step 2a — a new
code can be asked for at any time.
