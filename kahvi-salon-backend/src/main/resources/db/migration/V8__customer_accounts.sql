-- Customer accounts (public sign-up / login on the customer site). They can never reach /api/admin/** (ADMIN-only).
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('ADMIN', 'STAFF', 'CUSTOMER'));
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone VARCHAR(30);
