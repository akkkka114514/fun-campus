-- ----------------------------
-- payee_payout 打款单（结算出款：平台代收的钱按主体打款出账，补全资金闭环）
-- 打款成功记账：借主体待结算 / 贷渠道在途资金——负债清偿 + 资产提出；
-- uk_pending_key 保证同一主体同时仅一笔「打款中」单据（终态置 NULL，
-- MySQL 唯一索引不约束 NULL，等价于部分唯一索引），从根上杜绝并发超打
-- ----------------------------
CREATE TABLE IF NOT EXISTS `payee_payout` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `payout_no` varchar(40) NOT NULL COMMENT '打款单号（业务单号：记账幂等键 / 对账匹配键）',
  `payee_account_no` varchar(64) NOT NULL COMMENT '收款商户号（主体子户）',
  `payee_name` varchar(64) NULL COMMENT '收款主体名称（发起时快照，展示用）',
  `amount_fen` int NOT NULL COMMENT '打款金额（分）',
  `status` tinyint NOT NULL COMMENT '状态：1-打款中 2-打款成功 3-打款失败',
  `channel_payout_no` varchar(64) NULL COMMENT '渠道打款单号（受理后回写）',
  `pending_key` varchar(64) NULL COMMENT '打款防重键（打款中=收款商户号，终态置 NULL；唯一索引防同主体并发多笔在途打款）',
  `run_type` tinyint NOT NULL COMMENT '触发方式：1-定时任务 2-管理端手动',
  `fail_reason` varchar(255) NULL COMMENT '失败原因（受理失败 / 渠道失败回调）',
  `finish_time` datetime NULL COMMENT '打款完成时间（渠道侧）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted_flag` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已删除',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_payout_no`(`payout_no`) USING BTREE,
  UNIQUE KEY `uk_pending_key`(`pending_key`) USING BTREE,
  KEY `idx_payee_status`(`payee_account_no`, `status`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '打款单（结算出款）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- 菜单与权限（打款管理）
-- ----------------------------
INSERT INTO t_menu ( menu_name, menu_type, parent_id, path, component, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, create_user_id )
VALUES ( '打款管理', 2, 301, '/payout/list', '/business/funcampus/payout/payout-list.vue', false, false, true, false, 1, 1 );

SET @payout_menu_id = NULL;
SELECT t_menu.menu_id INTO @payout_menu_id FROM t_menu WHERE t_menu.menu_name = '打款管理' AND t_menu.parent_id = 301 AND t_menu.deleted_flag = 0;

INSERT INTO t_menu ( menu_name, menu_type, parent_id, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, api_perms, web_perms, context_menu_id, create_user_id )
VALUES ( '查询', 3, @payout_menu_id, false, false, true, false, 1, 'payout:query', 'payout:query', @payout_menu_id, 1 );

INSERT INTO t_menu ( menu_name, menu_type, parent_id, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, api_perms, web_perms, context_menu_id, create_user_id )
VALUES ( '发起打款', 3, @payout_menu_id, false, false, true, false, 1, 'payout:run', 'payout:run', @payout_menu_id, 1 );

UPDATE t_menu SET sort = 260 WHERE menu_name = '打款管理' AND parent_id = 301 AND deleted_flag = 0;

# 菜单与按钮权限关联到角色（1-admin 管理端管理员；2-organization 组织账号）
INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
VALUES ( 1, @payout_menu_id, NOW(), NOW() ), ( 2, @payout_menu_id, NOW(), NOW() );

INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
SELECT 1, t_menu.menu_id, NOW(), NOW() FROM t_menu WHERE t_menu.parent_id = @payout_menu_id AND t_menu.deleted_flag = 0;

INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
SELECT 2, t_menu.menu_id, NOW(), NOW() FROM t_menu WHERE t_menu.parent_id = @payout_menu_id AND t_menu.deleted_flag = 0;

-- ----------------------------
-- 打款结算任务注册（每日 04:00，在对账 03:00 之后）
-- ----------------------------
DELETE FROM `t_smart_job` WHERE `job_class` = 'com.akkkka.module.support.pay.job.PayoutSettleJob';
INSERT INTO `t_smart_job`
  (`job_name`, `job_class`, `trigger_type`, `trigger_value`, `enabled_flag`, `param`, `sort`, `remark`, `deleted_flag`, `update_name`, `create_time`, `update_time`)
VALUES
  ('打款结算', 'com.akkkka.module.support.pay.job.PayoutSettleJob', 'cron', '0 0 4 * * *', 1, NULL, 5,
   '每日凌晨将各主体「主体待结算」余额自动打款出账（渠道受理后异步回调入账；同主体同时仅一笔在途打款）', 0, '管理员', NOW(), NOW());

-- 验证
SELECT '== 打款表 ==' AS section;
SHOW TABLES LIKE 'payee_payout';
SELECT '== 菜单 ==' AS section;
SELECT menu_id, menu_name, parent_id, api_perms FROM t_menu WHERE (menu_name = '打款管理' OR api_perms LIKE 'payout:%') AND deleted_flag = 0;
SELECT '== 打款Job ==' AS section;
SELECT job_id, job_name, job_class, trigger_value, enabled_flag FROM t_smart_job WHERE job_class LIKE '%PayoutSettle%';
