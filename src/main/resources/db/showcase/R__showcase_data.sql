-- Showcase data for the live sites, so visitors see real-looking passports straight away.
-- Loaded when the Flyway locations include classpath:db/showcase (prod and dev do this by default;
-- set FLYWAY_LOCATIONS=classpath:db/migration to turn it off). Tests never load it.
--
-- Repeatable migration: re-run whenever this file changes, so every statement is idempotent.
-- No ADMIN account is created here; the real admin comes from ADMIN_EMAIL / ADMIN_PASSWORD.
-- Every showcase account's password is  Demo@1234  (BCrypt, strength 10). Emails use example.com.
--   tanvir.ahmed@example.com   SELLER, BUYER   owns a laptop fleet, sold one laptop, offers a desktop
--   nusrat.jahan@example.com   SELLER, BUYER   owns three laptops, shares one history
--   farhan.kabir@example.com   BUYER           bought a used laptop, can view a shared history
--   sadia.islam@example.com    BUYER           owns a desktop, has a transfer offer waiting
--   rakib.hasan@example.com    REPAIR_SHOP     TechCare Service Centre, Khulna (approved)
--   mahmuda.akter@example.com  REPAIR_SHOP     Digital Doctor, Dhaka (approved)
--   imran.hossain@example.com  REPAIR_SHOP     LaptopFix Chattogram (approved)
--   sabbir.rahman@example.com  BUYER           applied for PC Clinic Rajshahi (pending)

-- ---------------------------------------------------------------- accounts
INSERT INTO users (name, email, password_hash, created_at, created_by)
SELECT v.name, v.email, '$2a$10$a2HiTA6qLjRiCnVhjRJj5.1Kj0Dy5vUombwrj0Lz1u1X3El7WqigC', v.joined::timestamptz, 'showcase'
FROM (VALUES ('Tanvir Ahmed',  'tanvir.ahmed@example.com',  '2025-01-06'),
             ('Nusrat Jahan',  'nusrat.jahan@example.com',  '2025-01-19'),
             ('Farhan Kabir',  'farhan.kabir@example.com',  '2025-02-02'),
             ('Sadia Islam',   'sadia.islam@example.com',   '2025-03-11'),
             ('Rakib Hasan',   'rakib.hasan@example.com',   '2024-12-15'),
             ('Mahmuda Akter', 'mahmuda.akter@example.com', '2025-01-04'),
             ('Imran Hossain', 'imran.hossain@example.com', '2025-02-21'),
             ('Sabbir Rahman', 'sabbir.rahman@example.com', '2025-11-28')) AS v(name, email, joined)
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM (VALUES ('tanvir.ahmed@example.com', 'SELLER'),  ('tanvir.ahmed@example.com', 'BUYER'),
             ('nusrat.jahan@example.com', 'SELLER'),  ('nusrat.jahan@example.com', 'BUYER'),
             ('farhan.kabir@example.com', 'BUYER'),   ('sadia.islam@example.com', 'BUYER'),
             ('rakib.hasan@example.com', 'REPAIR_SHOP'), ('mahmuda.akter@example.com', 'REPAIR_SHOP'),
             ('imran.hossain@example.com', 'REPAIR_SHOP'), ('sabbir.rahman@example.com', 'BUYER')) AS v(email, role)
JOIN users u ON u.email = v.email
JOIN roles r ON r.name = v.role
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------- repair shops
INSERT INTO repair_shops (manager_id, name, address, licence_no, status, approved_by, approved_at, created_at, created_by)
SELECT m.id, v.name, v.address, v.licence, v.status,
       CASE WHEN v.status = 'APPROVED' THEN (SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                                              WHERE r.name = 'ADMIN' ORDER BY ur.user_id LIMIT 1) END,
       CASE WHEN v.status = 'APPROVED' THEN v.applied::timestamptz + INTERVAL '1 day' END,
       v.applied::timestamptz, 'showcase'
FROM (VALUES ('rakib.hasan@example.com',   'TechCare Service Centre', '27 KDA Avenue, Khulna 9100',            'TL-KHL-2019-04412', 'APPROVED', '2024-12-15'),
             ('mahmuda.akter@example.com', 'Digital Doctor',          'Shop 214, Multiplan Centre, Elephant Road, Dhaka 1205', 'TL-DHK-2017-18830', 'APPROVED', '2025-01-04'),
             ('imran.hossain@example.com', 'LaptopFix Chattogram',    '5 CDA Avenue, GEC Circle, Chattogram 4000', 'TL-CTG-2021-07154', 'APPROVED', '2025-02-21'),
             ('sabbir.rahman@example.com', 'PC Clinic Rajshahi',      '88 Shaheb Bazar Road, Rajshahi 6100',   'TL-RAJ-2025-00931', 'PENDING',  '2025-11-28'))
     AS v(email, name, address, licence, status, applied)
JOIN users m ON m.email = v.email
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------- devices
INSERT INTO products (public_code, serial_number, brand, model, purchase_date, owner_id, category_id, created_at, updated_at, created_by)
SELECT v.code, v.serial, v.brand, v.model, v.purchased::date, u.id, c.id, v.purchased::timestamptz, v.purchased::timestamptz, 'showcase'
FROM (VALUES ('LLK7M2Q9XH4R', '5CD3482KQ1', 'Dell',   'Latitude 7440',          '2023-02-18', 'LAPTOP',  'tanvir.ahmed@example.com'),
             ('LLP3W8N5TC6A', 'PF4TQ8Z2',   'Lenovo', 'ThinkPad T14 Gen 4',     '2024-01-09', 'LAPTOP',  'tanvir.ahmed@example.com'),
             ('LLB9F4R7MZ2D', 'CZC2265BRX', 'HP',     'EliteDesk 800 G6 Tower', '2022-06-30', 'DESKTOP', 'tanvir.ahmed@example.com'),
             ('LLX2H6J8QV5E', 'C02HX4M2Q6L4', 'Apple', 'MacBook Air 13 (M2)',   '2023-09-14', 'LAPTOP',  'nusrat.jahan@example.com'),
             ('LLD5T1K9WR3G', 'R9NRKD03M41', 'ASUS',  'ROG Strix G16 G614',     '2024-05-02', 'LAPTOP',  'nusrat.jahan@example.com'),
             ('LLQ1N7G4YF8K', 'PW0B3K7Y',   'Lenovo', 'IdeaPad Slim 5 14',      '2025-02-25', 'LAPTOP',  'nusrat.jahan@example.com'),
             ('LLM8C4V2NS7H', 'NXK6TSI00H2', 'Acer',  'Aspire 5 A515-57',       '2022-11-20', 'LAPTOP',  'farhan.kabir@example.com'),
             ('LLR6Z3E5PB9J', '8HQ7SD3',    'Dell',   'OptiPlex 7010 SFF',      '2023-04-11', 'DESKTOP', 'sadia.islam@example.com'))
     AS v(code, serial, brand, model, purchased, category, owner)
JOIN users u ON u.email = v.owner
JOIN product_categories c ON c.code = v.category
ON CONFLICT (public_code) DO NOTHING;

-- ---------------------------------------------------------------- warranties (some active, some expired)
INSERT INTO warranties (product_id, provider, start_date, end_date, terms, created_by)
SELECT p.id, v.provider, v.starts::date, v.ends::date, v.terms, 'showcase'
FROM (VALUES ('LLK7M2Q9XH4R', 'Dell ProSupport',            '2023-02-18', '2027-02-18', 'Next-business-day on-site repair, parts and labour'),
             ('LLP3W8N5TC6A', 'Lenovo Premier Support',     '2024-01-09', '2027-01-09', 'Parts, labour and accidental damage protection'),
             ('LLB9F4R7MZ2D', 'HP Care Pack',               '2022-06-30', '2025-06-30', 'Three years parts and labour, return to depot'),
             ('LLX2H6J8QV5E', 'AppleCare+',                 '2023-09-14', '2026-09-14', 'Hardware coverage and two accidental-damage incidents a year'),
             ('LLD5T1K9WR3G', 'ASUS Perfect Warranty',      '2024-05-02', '2027-05-02', 'Manufacturer warranty plus one-time accidental damage'),
             ('LLQ1N7G4YF8K', 'Lenovo Standard Warranty',   '2025-02-25', '2027-02-25', 'Two years carry-in'),
             ('LLM8C4V2NS7H', 'Acer International Warranty','2022-11-20', '2023-11-20', 'One year carry-in'),
             ('LLR6Z3E5PB9J', 'Dell ProSupport',            '2023-04-11', '2027-04-11', 'Four years next-business-day on-site'))
     AS v(code, provider, starts, ends, terms)
JOIN products p ON p.public_code = v.code
WHERE NOT EXISTS (SELECT 1 FROM warranties w WHERE w.product_id = p.id AND w.provider = v.provider);

-- ---------------------------------------------------------------- ownership history
INSERT INTO ownership_history (product_id, owner_id, owned_from, owned_to, created_by)
SELECT p.id, u.id, v.owned_from::timestamptz, v.owned_to::timestamptz, 'showcase'
FROM (VALUES ('LLK7M2Q9XH4R', 'tanvir.ahmed@example.com', '2023-02-18', NULL),
             ('LLP3W8N5TC6A', 'tanvir.ahmed@example.com', '2024-01-09', NULL),
             ('LLB9F4R7MZ2D', 'tanvir.ahmed@example.com', '2022-06-30', NULL),
             ('LLX2H6J8QV5E', 'nusrat.jahan@example.com', '2023-09-14', NULL),
             ('LLD5T1K9WR3G', 'nusrat.jahan@example.com', '2024-05-02', NULL),
             ('LLQ1N7G4YF8K', 'nusrat.jahan@example.com', '2025-02-25', NULL),
             ('LLM8C4V2NS7H', 'tanvir.ahmed@example.com', '2022-11-20', '2025-07-15 11:30:00+06'),
             ('LLM8C4V2NS7H', 'farhan.kabir@example.com', '2025-07-15 11:30:00+06', NULL),
             ('LLR6Z3E5PB9J', 'sadia.islam@example.com',  '2023-04-11', NULL))
     AS v(code, email, owned_from, owned_to)
JOIN products p ON p.public_code = v.code
JOIN users u ON u.email = v.email
WHERE NOT EXISTS (SELECT 1 FROM ownership_history h WHERE h.product_id = p.id AND h.owner_id = u.id);

-- ---------------------------------------------------------------- parts catalogue
INSERT INTO parts (name, part_number, kind, created_by) VALUES
    ('Dell 4-cell 54Wh battery',          'DL-BAT-54WH-7440',   'BATTERY',    'showcase'),
    ('Lenovo 57Wh battery L21M3P73',      'LN-BAT-L21M3P73',    'BATTERY',    'showcase'),
    ('Samsung 990 PRO 1TB NVMe SSD',      'SS-990PRO-1TB',      'STORAGE',    'showcase'),
    ('Crucial 16GB DDR5 4800 SODIMM',     'CT16G48C40S5',       'MEMORY',     'showcase'),
    ('ASUS ROG Strix G16 CPU fan',        'AS-FAN-G614-CPU',    'FAN',        'showcase'),
    ('Apple MagSafe 3 charging port',     'AP-MAGSAFE3-PORT',   'OTHER',      'showcase'),
    ('Acer Aspire 5 keyboard (US)',       'AC-KB-A515-US',      'OTHER',      'showcase'),
    ('Arctic MX-6 thermal compound 4g',   'AR-MX6-4G',          'CONSUMABLE', 'showcase'),
    ('HP 500W 80+ Platinum power supply', 'HP-PSU-500W-800G6',  'OTHER',      'showcase')
ON CONFLICT (part_number) DO NOTHING;

-- ---------------------------------------------------------------- service records
INSERT INTO service_records (product_id, repair_shop_id, service_date, service_type, description, cost,
                             evidence_url, created_at, updated_at, created_by)
SELECT p.id, s.id, v.service_date::date, v.service_type, v.description, v.cost::numeric, v.evidence,
       v.service_date::timestamptz + INTERVAL '15 hours', v.service_date::timestamptz + INTERVAL '15 hours', m.email
FROM (VALUES
    ('LLK7M2Q9XH4R', 'TL-KHL-2019-04412', '2024-03-12', 'MAINTENANCE', 'Annual service: cleaned fans and heat sink, replaced thermal compound, updated BIOS to 1.14', '1800.00', NULL),
    ('LLK7M2Q9XH4R', 'TL-KHL-2019-04412', '2025-04-08', 'REPAIR',      'Battery health at 61%. Replaced with a genuine Dell 54Wh battery and recalibrated', '7400.00', 'https://example.com/invoices/techcare-25-0408.pdf'),
    ('LLK7M2Q9XH4R', 'TL-KHL-2019-04412', '2025-10-21', 'INSPECTION',  'Pre-sale inspection: keyboard, ports, display and battery checked, all passed', '600.00', NULL),
    ('LLP3W8N5TC6A', 'TL-KHL-2019-04412', '2025-01-15', 'REPAIR',      'Upgraded to 32GB: added a Crucial 16GB DDR5 module', '6200.00', NULL),
    ('LLB9F4R7MZ2D', 'TL-DHK-2017-18830', '2024-08-03', 'REPAIR',      'Random shutdowns under load. Replaced the power supply and tested for 4 hours', '9500.00', 'https://example.com/invoices/digitaldoctor-24-0803.pdf'),
    ('LLB9F4R7MZ2D', 'TL-DHK-2017-18830', '2025-08-19', 'MAINTENANCE', 'Dust clean-out and replaced the system SSD with a 1TB NVMe drive, data migrated', '14800.00', NULL),
    ('LLX2H6J8QV5E', 'TL-DHK-2017-18830', '2025-03-02', 'REPAIR',      'Intermittent charging. Replaced the MagSafe 3 charging port', '8900.00', NULL),
    ('LLD5T1K9WR3G', 'TL-CTG-2021-07154', '2025-06-27', 'REPAIR',      'CPU fan grinding noise. Replaced the CPU fan and repasted the CPU and GPU', '5600.00', NULL),
    ('LLD5T1K9WR3G', 'TL-CTG-2021-07154', '2025-06-27', 'MAINTENANCE', 'Duplicate entry for the fan replacement job', NULL, NULL),
    ('LLM8C4V2NS7H', 'TL-KHL-2019-04412', '2023-12-05', 'REPAIR',      'Liquid spill on keyboard. Replaced the keyboard, board cleaned and checked', '4300.00', NULL),
    ('LLM8C4V2NS7H', 'TL-CTG-2021-07154', '2025-07-20', 'INSPECTION',  'New-owner check after purchase: battery 84%, SSD healthy, no faults found', '500.00', NULL),
    ('LLR6Z3E5PB9J', 'TL-DHK-2017-18830', '2025-05-14', 'MAINTENANCE', 'Office fleet service: dust clean-out, firmware and driver updates', '1500.00', NULL))
     AS v(code, licence, service_date, service_type, description, cost, evidence)
JOIN products p ON p.public_code = v.code
JOIN repair_shops s ON s.licence_no = v.licence
JOIN users m ON m.id = s.manager_id
WHERE NOT EXISTS (SELECT 1 FROM service_records r WHERE r.product_id = p.id AND r.description = v.description);

UPDATE service_records
SET voided = TRUE, void_reason = 'Duplicate of the fan replacement record on the same day',
    voided_at = created_at + INTERVAL '2 hours'
WHERE description = 'Duplicate entry for the fan replacement job' AND voided = FALSE;

INSERT INTO service_record_parts (service_record_id, part_id, quantity, is_genuine)
SELECT r.id, pt.id, v.quantity, v.genuine
FROM (VALUES ('Annual service: cleaned fans and heat sink, replaced thermal compound, updated BIOS to 1.14', 'AR-MX6-4G', 1, TRUE),
             ('Battery health at 61%. Replaced with a genuine Dell 54Wh battery and recalibrated', 'DL-BAT-54WH-7440', 1, TRUE),
             ('Upgraded to 32GB: added a Crucial 16GB DDR5 module', 'CT16G48C40S5', 1, TRUE),
             ('Random shutdowns under load. Replaced the power supply and tested for 4 hours', 'HP-PSU-500W-800G6', 1, TRUE),
             ('Dust clean-out and replaced the system SSD with a 1TB NVMe drive, data migrated', 'SS-990PRO-1TB', 1, TRUE),
             ('Intermittent charging. Replaced the MagSafe 3 charging port', 'AP-MAGSAFE3-PORT', 1, FALSE),
             ('CPU fan grinding noise. Replaced the CPU fan and repasted the CPU and GPU', 'AS-FAN-G614-CPU', 1, TRUE),
             ('CPU fan grinding noise. Replaced the CPU fan and repasted the CPU and GPU', 'AR-MX6-4G', 1, TRUE),
             ('Liquid spill on keyboard. Replaced the keyboard, board cleaned and checked', 'AC-KB-A515-US', 1, FALSE))
     AS v(description, part_number, quantity, genuine)
JOIN service_records r ON r.description = v.description
JOIN parts pt ON pt.part_number = v.part_number
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------- transfers and sharing
INSERT INTO ownership_transfers (product_id, from_user_id, to_user_id, status, accepted_at, completed_at, closed_at, created_at, created_by)
SELECT p.id, f.id, t.id, v.status, v.accepted::timestamptz, v.completed::timestamptz, v.completed::timestamptz,
       v.created::timestamptz, 'showcase'
FROM (VALUES ('LLM8C4V2NS7H', 'tanvir.ahmed@example.com', 'farhan.kabir@example.com', 'COMPLETED',
              '2025-07-12 18:05:00+06', '2025-07-13 09:40:00+06', '2025-07-15 11:30:00+06'),
             ('LLB9F4R7MZ2D', 'tanvir.ahmed@example.com', 'sadia.islam@example.com', 'PENDING',
              '2025-12-01 16:20:00+06', NULL, NULL))
     AS v(code, from_email, to_email, status, created, accepted, completed)
JOIN products p ON p.public_code = v.code
JOIN users f ON f.email = v.from_email
JOIN users t ON t.email = v.to_email
WHERE NOT EXISTS (SELECT 1 FROM ownership_transfers x WHERE x.product_id = p.id AND x.to_user_id = t.id);

INSERT INTO product_access_grants (product_id, grantee_id, expires_at, created_by)
SELECT p.id, u.id, now() + INTERVAL '30 days', 'showcase'
FROM products p, users u
WHERE p.public_code = 'LLX2H6J8QV5E' AND u.email = 'farhan.kabir@example.com'
  AND NOT EXISTS (SELECT 1 FROM product_access_grants g WHERE g.product_id = p.id AND g.grantee_id = u.id);
