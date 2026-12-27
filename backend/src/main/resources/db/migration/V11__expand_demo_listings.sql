-- Extend the V10 fixtures only when demo data is enabled.
INSERT INTO businesses (id,owner_id,city_id,name,category,area,address,description,status,is_demo)
SELECT CONCAT('71000000-0000-4000-8000-00000000000',s.n),b.owner_id,b.city_id,
       CONCAT('Sample ',s.shop),s.category,b.area,b.address,b.description,'APPROVED',true
FROM businesses b
CROSS JOIN (
  SELECT 2 n,'Garden Cafe' shop,'Food' category
  UNION ALL SELECT 3,'Family Pharmacy','Healthcare'
  UNION ALL SELECT 4,'Market Street Stationery','Shopping'
  UNION ALL SELECT 5,'Quick Print Centre','Services'
  UNION ALL SELECT 6,'Learning Academy','Education'
  UNION ALL SELECT 7,'Career Centre','Jobs'
) s
WHERE '${demo-data-enabled}'='true' AND b.is_demo AND b.id='71000000-0000-4000-8000-000000000001';

-- Published for browsing, with zero stock to prevent checkout.
INSERT INTO products (id,business_id,name,category,description,price,variant_label,in_stock,stock_quantity,published)
SELECT CONCAT('75000000-0000-4000-8000-00000000000',p.n),b.id,CONCAT('Sample ',p.item),b.category,
       'Demo product for preview only. Unavailable for purchase.',p.price,p.unit_label,false,0,true
FROM (
  SELECT 1 n,'Wheat Flour' item,210 price,'5 kg' unit_label
  UNION ALL SELECT 2,'Vegetable Thali',120,'1 plate'
  UNION ALL SELECT 3,'First Aid Kit',250,'12 pieces'
  UNION ALL SELECT 4,'Ruled Notebook',65,'180 pages'
  UNION ALL SELECT 5,'Photo Prints',90,'Set of 6'
  UNION ALL SELECT 6,'Math Workbook',150,'Grade 5'
  UNION ALL SELECT 7,'Interview Preparation Guide',180,'Paperback'
) p
JOIN businesses b ON b.id=CONCAT('71000000-0000-4000-8000-00000000000',p.n)
WHERE '${demo-data-enabled}'='true' AND b.is_demo;

INSERT INTO users (id,email,display_name,password_hash,active)
SELECT CONCAT('76000000-0000-4000-8000-',RIGHT(c.id,12)),CONCAT('demo-service-',RIGHT(c.id,2),'@degloorone.invalid'),
       CONCAT('Sample ',c.name),'!',false
FROM service_categories c
WHERE '${demo-data-enabled}'='true' AND c.id IN (
  '50000000-0000-4000-8000-000000000002','50000000-0000-4000-8000-000000000003',
  '50000000-0000-4000-8000-000000000004','50000000-0000-4000-8000-000000000006'
);

INSERT INTO service_providers (id,user_id,city_id,name,area,phone,description,status,available,is_demo)
SELECT CONCAT('72000000-0000-4000-8000-',RIGHT(u.id,12)),u.id,p.city_id,CONCAT(u.display_name,' Services'),
       p.area,p.phone,p.description,'APPROVED',false,true
FROM users u CROSS JOIN service_providers p
WHERE '${demo-data-enabled}'='true' AND p.id='72000000-0000-4000-8000-000000000001' AND p.is_demo
  AND u.id LIKE '76000000-0000-4000-8000-00000000000_' AND u.email LIKE 'demo-service-__@degloorone.invalid';

INSERT INTO service_provider_categories (provider_id,category_id)
SELECT p.id,c.id FROM service_providers p
JOIN service_categories c ON p.user_id=CONCAT('76000000-0000-4000-8000-',RIGHT(c.id,12))
WHERE '${demo-data-enabled}'='true' AND p.is_demo AND c.id LIKE '50000000-0000-4000-8000-00000000000_';

INSERT INTO jobs (id,employer_id,title,category,area,description,requirements,employment_type,vacancies,apply_by,status,published_at)
SELECT CONCAT('74000000-0000-4000-8000-00000000000',s.n),j.employer_id,CONCAT('Sample ',s.title),
       s.category,j.area,j.description,j.requirements,s.job_type,s.openings,DATE_ADD(CURRENT_DATE, INTERVAL 30 DAY),'PUBLISHED',CURRENT_TIMESTAMP(6)
FROM jobs j CROSS JOIN (
  SELECT 2 n,'Delivery Associate' title,'Delivery' category,'FULL_TIME' job_type,3 openings
  UNION ALL SELECT 3,'Math Tutor','Education','PART_TIME',2
  UNION ALL SELECT 4,'Kitchen Assistant','Food','FULL_TIME',1
) s
WHERE '${demo-data-enabled}'='true' AND j.id='74000000-0000-4000-8000-000000000001';

