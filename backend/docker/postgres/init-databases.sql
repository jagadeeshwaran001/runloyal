CREATE DATABASE tenant_db;
CREATE DATABASE catalog_db;
CREATE DATABASE booking_db;

\connect booking_db;
CREATE EXTENSION IF NOT EXISTS btree_gist;
