-- Demo data for local development and the final demo. Loaded only when the Flyway locations
-- include classpath:db/seed (the dev profile does this; prod and test do not).
--
-- Repeatable migration: Flyway re-runs it whenever this file changes, so every statement is
-- idempotent (ON CONFLICT / WHERE NOT EXISTS) and never duplicates rows.
--
-- Every demo account's password is  Demo@1234  (BCrypt, strength 10).
--   admin@lifeledger.dev  ADMIN
--   seller@lifeledger.dev SELLER       owns the two demo products
--   buyer@lifeledger.dev  BUYER        has a share grant on the laptop, a pending transfer for the desktop
--   shop@lifeledger.dev   REPAIR_SHOP  manages "FixIt Khulna" (APPROVED)
--   shop2@lifeledger.dev  BUYER        applied for "QuickFix Dhaka" (PENDING, for the admin review queue)

-- ---------------------------------------------------------------- users and roles
INSERT INTO users (name, email, password_hash, created_by) VALUES
    ('Admin User',     'admin@lifeledger.dev',  '$2a$10$a2HiTA6qLjRiCnVhjRJj5.1Kj0Dy5vUombwrj0Lz1u1X3El7WqigC', 'seed'),
    ('Seller One',     'seller@lifeledger.dev', '$2a$10$a2HiTA6qLjRiCnVhjRJj5.1Kj0Dy5vUombwrj0Lz1u1X3El7WqigC', 'seed'),
    ('Buyer One',      'buyer@lifeledger.dev',  '$2a$10$a2HiTA6qLjRiCnVhjRJj5.1Kj0Dy5vUombwrj0Lz1u1X3El7WqigC', 'seed'),
    ('FixIt Manager',  'shop@lifeledger.dev',   '$2a$10$a2HiTA6qLjRiCnVhjRJj5.1Kj0Dy5vUombwrj0Lz1u1X3El7WqigC', 'seed'),
    ('QuickFix Owner', 'shop2@lifeledger.dev',  '$2a$10$a2HiTA6qLjRiCnVhjRJj5.1Kj0Dy5vUombwrj0Lz1u1X3El7WqigC', 'seed')
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM (VALUES ('admin@lifeledger.dev', 'ADMIN'),
             ('seller@lifeledger.dev', 'SELLER'),
             ('buyer@lifeledger.dev', 'BUYER'),
             ('shop@lifeledger.dev', 'REPAIR_SHOP'),
             ('shop2@lifeledger.dev', 'BUYER')) AS v(email, role)
JOIN users u ON u.email = v.email
JOIN roles r ON r.name = v.role
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------- repair shops
INSERT INTO repair_shops (manager_id, name, address, licence_no, status, approved_by, approved_at, created_by)
SELECT m.id, 'FixIt Khulna', '12 KDA Avenue, Khulna', 'LIC-KHL-0001', 'APPROVED', a.id, now(), 'seed'
FROM users m, users a
WHERE m.email = 'shop@lifeledger.dev' AND a.email = 'admin@lifeledger.dev'
ON CONFLICT DO NOTHING;

INSERT INTO repair_shops (manager_id, name, address, licence_no, status, created_by)
SELECT m.id, 'QuickFix Dhaka', '45 Elephant Road, Dhaka', 'LIC-DHK-0002', 'PENDING', 'seed'
FROM users m
WHERE m.email = 'shop2@lifeledger.dev'
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------- products, warranty, history
INSERT INTO products (public_code, serial_number, brand, model, purchase_date, owner_id, category_id, created_by)
SELECT v.code, v.serial, v.brand, v.model, v.purchased::date, u.id, c.id, 'seed'
FROM (VALUES ('LLDEMO0001', 'CN-0XPS13-2024-7781', 'Dell', 'XPS 13 9340', '2024-03-10', 'LAPTOP'),
             ('LLDEMO0002', 'HP-PRO400-G9-55120', 'HP', 'Pro Tower 400 G9', '2023-08-22', 'DESKTOP'))
     AS v(code, serial, brand, model, purchased, category)
JOIN users u ON u.email = 'seller@lifeledger.dev'
JOIN product_categories c ON c.code = v.category
ON CONFLICT (public_code) DO NOTHING;

INSERT INTO warranties (product_id, provider, start_date, end_date, terms, created_by)
SELECT p.id, 'Dell Premium Care', DATE '2024-03-10', DATE '2027-03-10', 'Parts and labour, on-site', 'seed'
FROM products p
WHERE p.public_code = 'LLDEMO0001'
  AND NOT EXISTS (SELECT 1 FROM warranties w WHERE w.product_id = p.id AND w.provider = 'Dell Premium Care');

INSERT INTO ownership_history (product_id, owner_id, owned_from, created_by)
SELECT p.id, p.owner_id, p.purchase_date::timestamptz, 'seed'
FROM products p
WHERE p.public_code IN ('LLDEMO0001', 'LLDEMO0002')
  AND NOT EXISTS (SELECT 1 FROM ownership_history h WHERE h.product_id = p.id);

-- ---------------------------------------------------------------- parts catalogue
INSERT INTO parts (name, part_number, kind, created_by) VALUES
    ('Battery 56Wh',         'BAT-56',       'BATTERY',    'seed'),
    ('Cooling fan XPS 13',   'FAN-XPS13',    'FAN',        'seed'),
    ('NVMe SSD 512GB',       'SSD-NVME-512', 'STORAGE',    'seed'),
    ('8GB DDR4 3200 SODIMM', 'RAM-DDR4-8G',  'MEMORY',     'seed'),
    ('Thermal paste 1g',     'TP-1G',        'CONSUMABLE', 'seed')
ON CONFLICT (part_number) DO NOTHING;

-- ---------------------------------------------------------------- service records (laptop)
INSERT INTO service_records (product_id, repair_shop_id, service_date, service_type, description, cost,
                             evidence_url, created_at, updated_at, created_by)
SELECT p.id, s.id, v.service_date::date, v.service_type, v.description, v.cost::numeric,
       v.evidence_url, v.service_date::timestamptz, v.service_date::timestamptz, 'shop@lifeledger.dev'
FROM (VALUES ('2025-02-14', 'MAINTENANCE', 'Cleaned fan and replaced thermal paste', '1200.00', NULL),
             ('2025-09-03', 'REPAIR', 'Battery swelling, replaced battery', '6500.00',
              'https://example.com/invoices/fixit-2025-0903.pdf'),
             ('2025-09-03', 'INSPECTION', 'Inspection entered on the wrong product', NULL, NULL))
     AS v(service_date, service_type, description, cost, evidence_url)
JOIN products p ON p.public_code = 'LLDEMO0001'
JOIN repair_shops s ON s.licence_no = 'LIC-KHL-0001'
WHERE NOT EXISTS (SELECT 1 FROM service_records r WHERE r.product_id = p.id AND r.description = v.description);

UPDATE service_records
SET voided = TRUE, void_reason = 'Entered on the wrong product', voided_at = created_at + INTERVAL '1 hour'
WHERE description = 'Inspection entered on the wrong product' AND voided = FALSE;

INSERT INTO service_record_parts (service_record_id, part_id, quantity, is_genuine)
SELECT r.id, pt.id, v.quantity, v.genuine
FROM (VALUES ('Cleaned fan and replaced thermal paste', 'TP-1G', 1, TRUE),
             ('Battery swelling, replaced battery', 'BAT-56', 1, TRUE))
     AS v(description, part_number, quantity, genuine)
JOIN service_records r ON r.description = v.description
JOIN products p ON p.id = r.product_id AND p.public_code = 'LLDEMO0001'
JOIN parts pt ON pt.part_number = v.part_number
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------- sharing and transfer
INSERT INTO product_access_grants (product_id, grantee_id, expires_at, created_by)
SELECT p.id, u.id, now() + INTERVAL '30 days', 'seed'
FROM products p, users u
WHERE p.public_code = 'LLDEMO0001' AND u.email = 'buyer@lifeledger.dev'
  AND NOT EXISTS (SELECT 1 FROM product_access_grants g
                  WHERE g.product_id = p.id AND g.grantee_id = u.id AND g.revoked_at IS NULL);

INSERT INTO ownership_transfers (product_id, from_user_id, to_user_id, status, created_by)
SELECT p.id, p.owner_id, u.id, 'PENDING', 'seed'
FROM products p, users u
WHERE p.public_code = 'LLDEMO0002' AND u.email = 'buyer@lifeledger.dev'
  AND p.owner_id <> u.id
  AND NOT EXISTS (SELECT 1 FROM ownership_transfers t WHERE t.product_id = p.id);
