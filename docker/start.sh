#!/bin/sh
set -eu
umask 077
if [ ! -f "$CATALOG_DB_PATH" ]; then
    seed=${CATALOG_SEED_PATH:-/seed/catalog.db}
    [ -r "$seed" ] || { echo "Referência SQLite indisponível." >&2; exit 1; }
    temporary=$(mktemp "$CATALOG_DB_PATH.XXXXXX")
    trap 'rm -f "$temporary"' EXIT
    sqlite3 -bail -readonly "$seed" ".backup '$temporary'"
    ln "$temporary" "$CATALOG_DB_PATH"
    rm -f "$temporary"
    trap - EXIT
fi
exec java -jar /app/app.jar "$@"
