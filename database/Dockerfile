FROM mysql:8.4

COPY init/01-create-databases.sql /docker-entrypoint-initdb.d/01-create-databases.sql
COPY init/02-init-users.sh /docker-entrypoint-initdb.d/02-init-users.sh
COPY schema/productdb-schema.sql /docker-entrypoint-initdb.d/03-productdb-schema.sql
COPY schema/userdb-schema.sql /docker-entrypoint-initdb.d/04-userdb-schema.sql
COPY schema/orderdb-schema.sql /docker-entrypoint-initdb.d/05-orderdb-schema.sql
COPY schema/paymentdb-schema.sql /docker-entrypoint-initdb.d/06-paymentdb-schema.sql

RUN chmod 755 /docker-entrypoint-initdb.d/02-init-users.sh
