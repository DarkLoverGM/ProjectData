-- Database-per-service: mỗi microservice có database riêng, không service nào đọc DB của service khác.
CREATE DATABASE auth_db;
CREATE DATABASE customer_db;
CREATE DATABASE cart_db;
CREATE DATABASE category_db;
CREATE DATABASE brand_db;
CREATE DATABASE product_db;
CREATE DATABASE shop_db;
CREATE DATABASE campaign_db;
CREATE DATABASE review_db;
CREATE DATABASE coupon_db;
CREATE DATABASE order_db;
CREATE DATABASE complaint_db;
CREATE DATABASE chat_db;

-- product-service: tìm kiếm không dấu + trigram
\connect product_db
CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
