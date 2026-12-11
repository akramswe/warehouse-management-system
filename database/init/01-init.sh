#!/bin/bash
# The image creates the application user before running this script.
# Connect as that user so all objects belong to the warehouse schema.
sqlplus -L -s "${APP_USER}/${APP_USER_PASSWORD}@//localhost:1521/FREEPDB1" @/warehouse-sql/schema.sql
if [ "$?" -ne 0 ]; then
    echo "Warehouse schema setup failed" >&2
    exit 1
fi
