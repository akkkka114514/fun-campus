SELECT '== 记账/对账表 ==' AS section;
SHOW TABLES LIKE 'ledger%';
SHOW TABLES LIKE 'channel_bill';
SHOW TABLES LIKE 'recon%';
SELECT '== 菜单 ==' AS section;
SELECT menu_id, menu_name, parent_id FROM t_menu WHERE menu_name IN ('账务查询', '对账管理') AND deleted_flag = 0;
SELECT '== 对账Job ==' AS section;
SELECT id, job_class, trigger_value, enabled_flag FROM t_smart_job WHERE job_class LIKE '%LedgerRecon%';
