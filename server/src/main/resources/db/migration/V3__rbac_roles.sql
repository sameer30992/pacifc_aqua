-- Map legacy roles → RBAC roles
UPDATE users SET role = 'SUPERADMIN' WHERE role = 'OWNER';
UPDATE users SET role = 'HELPER' WHERE role = 'PLANT';
