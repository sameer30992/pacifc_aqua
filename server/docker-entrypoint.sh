#!/bin/sh
set -e
mkdir -p /app/data/uploads/avatars /app/data/uploads/products
chown -R appuser:appuser /app/data
exec runuser -u appuser -- java -XX:MaxRAMPercentage=75.0 -jar /app/app.jar
