-- Bootstrap script run once by the postgres container on first start.
-- The "postgres-test" Spring profile connects to this database by default:
--   jdbc:postgresql://localhost:5432/ecommerce_test
CREATE DATABASE ecommerce_test;
