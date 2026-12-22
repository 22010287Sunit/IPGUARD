-- V8 previously created these optional guard triggers and table before failing.
-- Remove only those V8-owned objects; assignment rows and history are untouched.
DROP TRIGGER IF EXISTS trg_user_role_assignment_guard_after_insert;
DROP TRIGGER IF EXISTS trg_user_role_assignment_guard_after_update;
DROP TABLE IF EXISTS user_role_assignment_guard;
