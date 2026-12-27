CREATE TABLE community_directory_listings (
  id char(36) PRIMARY KEY,
  city_id char(36) NOT NULL,
  name varchar(150) NOT NULL,
  category varchar(80) NOT NULL,
  area varchar(100) NOT NULL,
  address varchar(300) NOT NULL,
  source_name varchar(100) NOT NULL,
  source_url varchar(500) NOT NULL,
  source_checked_at date NOT NULL,
  active boolean NOT NULL DEFAULT true,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (city_id) REFERENCES cities(id),
  INDEX community_directory_discovery(city_id,active,category,name)
) ENGINE=InnoDB;

INSERT INTO community_directory_listings
  (id,city_id,name,category,area,address,source_name,source_url,source_checked_at)
VALUES
  ('20000000-0000-4000-8000-000000000001','10000000-0000-4000-8000-000000000001','TUSHAR MEDICAL AND GENERAL STORES','Healthcare','Shahaji Nagar','Shop No 1, Chidrawar Complex, near Chidrawar Hospital, Shahaji Nagar, Degloor 431717','Promallu public directory','https://promallu.com/toprated/india/tushar-medical-and-general-stores-w7365l/','2026-12-26'),
  ('20000000-0000-4000-8000-000000000002','10000000-0000-4000-8000-000000000001','MEDX PHARMA DEGLOOR','Healthcare','Shahaji Nagar','Shop No 1, Sharad Pawar Complex, opposite Shri Lodge, Shahaji Nagar, Degloor 431717','Promallu public directory','https://promallu.com/toprated/india/medx-pharma-degloor-n3qm0y/','2026-12-26'),
  ('20000000-0000-4000-8000-000000000003','10000000-0000-4000-8000-000000000001','Shivmangal Medical Stores & Agency','Healthcare','Siddhart Nagar','Shop No 2, near Tukaram Nagri, Siddhart Nagar, Degloor 431717','Promallu public directory','https://promallu.com/toprated/india/shivmangal-medical-stores-agency-o2llgw/','2026-12-26'),
  ('20000000-0000-4000-8000-000000000004','10000000-0000-4000-8000-000000000001','Chandrai Resturent','Food','Siddhart Nagar','Shop No 1, Degloor Road, opposite New Bus Stand, Siddhart Nagar, Degloor 431717','Promallu public directory','https://promallu.com/toprated/india/chandrai-resturent-8elj93/','2026-12-26'),
  ('20000000-0000-4000-8000-000000000005','10000000-0000-4000-8000-000000000001','Superb Shop','Groceries','Pump House Road','Pump House Road, Degloor, Maharashtra 431717','Superb Shop website','https://superb-shopee.ueniweb.com/','2026-12-26');
