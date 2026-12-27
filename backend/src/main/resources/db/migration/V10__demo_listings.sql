ALTER TABLE businesses
  ADD COLUMN is_demo boolean NOT NULL DEFAULT false;

ALTER TABLE service_providers
  ADD COLUMN is_demo boolean NOT NULL DEFAULT false;

ALTER TABLE employer_profiles
  ADD COLUMN is_demo boolean NOT NULL DEFAULT false;

INSERT INTO users (id,email,display_name,password_hash,active)
SELECT '70000000-0000-4000-8000-000000000001','demo-business@degloorone.invalid','Demo Business Account','!',false WHERE '${demo-data-enabled}'='true'
UNION ALL SELECT '70000000-0000-4000-8000-000000000002','demo-service@degloorone.invalid','Demo Service Account','!',false WHERE '${demo-data-enabled}'='true'
UNION ALL SELECT '70000000-0000-4000-8000-000000000003','demo-employer@degloorone.invalid','Demo Employer Account','!',false WHERE '${demo-data-enabled}'='true';

INSERT INTO businesses
  (id,owner_id,city_id,name,category,area,address,description,status,is_demo)
SELECT '71000000-0000-4000-8000-000000000001','70000000-0000-4000-8000-000000000001','10000000-0000-4000-8000-000000000001',
   'Sample Neighborhood Grocery','Groceries','Degloor (demo)','Demo address - not a real location',
   'SAMPLE DATA ONLY. This is not a real business. Do not visit or contact.','APPROVED',true
WHERE '${demo-data-enabled}'='true';

INSERT INTO service_providers
  (id,user_id,city_id,name,area,phone,description,status,available,is_demo)
SELECT '72000000-0000-4000-8000-000000000001','70000000-0000-4000-8000-000000000002','10000000-0000-4000-8000-000000000001',
   'Sample Home Repair Provider','Degloor (demo)','9999999999',
   'SAMPLE DATA ONLY. Not a real service provider. Do not book or contact.','APPROVED',false,true
WHERE '${demo-data-enabled}'='true';

INSERT INTO service_provider_categories (provider_id,category_id)
SELECT '72000000-0000-4000-8000-000000000001','50000000-0000-4000-8000-000000000001' WHERE '${demo-data-enabled}'='true'
UNION ALL SELECT '72000000-0000-4000-8000-000000000001','50000000-0000-4000-8000-000000000005' WHERE '${demo-data-enabled}'='true';

INSERT INTO employer_profiles
  (id,user_id,city_id,name,area,phone,description,status,is_demo)
SELECT '73000000-0000-4000-8000-000000000001','70000000-0000-4000-8000-000000000003','10000000-0000-4000-8000-000000000001',
   'Sample Local Employer','Degloor (demo)','9999999999',
   'SAMPLE DATA ONLY. This is not a real employer. Do not contact.','APPROVED',true
WHERE '${demo-data-enabled}'='true';

INSERT INTO jobs
  (id,employer_id,title,category,area,description,requirements,employment_type,vacancies,apply_by,status,published_at)
SELECT '74000000-0000-4000-8000-000000000001','73000000-0000-4000-8000-000000000001',
   'Sample Retail Assistant','Retail/Sales','Degloor (demo)',
   'SAMPLE DATA ONLY. This is not a real job opening. Do not apply.',
   'Example requirements for layout preview only.','FULL_TIME',1,DATE_ADD(CURRENT_DATE, INTERVAL 30 DAY),'PUBLISHED',CURRENT_TIMESTAMP(6)
WHERE '${demo-data-enabled}'='true';
