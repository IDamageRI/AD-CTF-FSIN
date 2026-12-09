alter table report_exports
    add column if not exists source_snapshot text;
