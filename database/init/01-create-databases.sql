-- =============================================================================
-- Stage 2: Create Four Independent Databases (Microservices DB-per-Service)
-- Compatible with MySQL 8.0+ (local server and Docker entrypoint)
-- =============================================================================

CREATE DATABASE IF NOT EXISTS productdb
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS userdb
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS orderdb
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS paymentdb
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
