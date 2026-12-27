UPDATE businesses
SET name = SUBSTRING(name, 8),
    description = REPLACE(description, 'SAMPLE DATA ONLY.', 'DEMO DATA ONLY.')
WHERE is_demo
  AND id LIKE '71000000-0000-4000-8000-00000000000_'
  AND name LIKE 'Sample %';

UPDATE service_providers
SET name = SUBSTRING(name, 8),
    description = REPLACE(description, 'SAMPLE DATA ONLY.', 'DEMO DATA ONLY.')
WHERE is_demo
  AND id LIKE '72000000-0000-4000-8000-00000000000_'
  AND name LIKE 'Sample %';

UPDATE employer_profiles
SET name = SUBSTRING(name, 8),
    description = REPLACE(description, 'SAMPLE DATA ONLY.', 'DEMO DATA ONLY.')
WHERE is_demo
  AND id LIKE '73000000-0000-4000-8000-00000000000_'
  AND name LIKE 'Sample %';

UPDATE jobs
SET title = SUBSTRING(title, 8),
    description = REPLACE(description, 'SAMPLE DATA ONLY.', 'DEMO DATA ONLY.')
WHERE employer_id='73000000-0000-4000-8000-000000000001'
  AND id LIKE '74000000-0000-4000-8000-00000000000_'
  AND title LIKE 'Sample %';

UPDATE products
SET name = SUBSTRING(name, 8)
WHERE business_id IN (SELECT id FROM businesses WHERE is_demo)
  AND id LIKE '75000000-0000-4000-8000-00000000000_'
  AND name LIKE 'Sample %';

UPDATE users
SET display_name = SUBSTRING(display_name, 8)
WHERE email LIKE 'demo-service-__@degloorone.invalid'
  AND id LIKE '76000000-0000-4000-8000-00000000000_'
  AND display_name LIKE 'Sample %';
