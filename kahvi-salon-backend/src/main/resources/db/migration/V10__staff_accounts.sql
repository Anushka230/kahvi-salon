-- A STAFF login can be linked to one specialist so they see only their own appointments and earnings.
-- Plain column (no foreign key): removing a specialist simply leaves the login "not linked".
ALTER TABLE users ADD COLUMN IF NOT EXISTS staff_id UUID;
