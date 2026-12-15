-- M17: LOCAL bootstrap ADMIN for ops console. Password: Admin123! (change immediately in non-local).
-- BCrypt hash generated with Spring BCryptPasswordEncoder.

INSERT INTO users (id, email, password_hash, display_name, status, locale, timezone)
VALUES (
    '00000000-0000-4000-8000-0000000000a1',
    'admin@local.dev',
    '$2a$10$lGhtI2Ecubm1ooUgtDD6eeMNg2fZs99dOYW6xUynWdcj7fduaZQ.O',
    'LOCAL Admin',
    'ACTIVE',
    'zh-CN',
    'UTC'
)
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM users u
CROSS JOIN roles r
WHERE u.email = 'admin@local.dev' AND r.code = 'ADMIN'
ON CONFLICT DO NOTHING;

INSERT INTO accounts (id, user_id, account_type, mode, status)
SELECT
    '00000000-0000-4000-8000-0000000000a2',
    u.id,
    'SPOT',
    'LOCAL',
    'ACTIVE'
FROM users u
WHERE u.email = 'admin@local.dev'
ON CONFLICT (user_id, account_type, mode) DO NOTHING;
