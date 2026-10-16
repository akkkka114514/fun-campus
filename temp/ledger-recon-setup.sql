-- ----------------------------
-- 1. ledger_account 记账账户（复式记账：科目 × 收款商户号 维度）
--    复式记账科目：渠道在途资金（资产，借增贷减）；主体待结算（负债，贷增借减）
-- ----------------------------
CREATE TABLE IF NOT EXISTS `ledger_account` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `subject_code` varchar(32) NOT NULL COMMENT '科目代码：CHANNEL_IN_TRANSIT-渠道在途资金(资产) PAYEE_PAYABLE-主体待结算(负债)',
  `payee_account_no` varchar(64) NOT NULL COMMENT '收款商户号（账户子户维度，与真实渠道 mch_id 一致）',
  `debit_total_fen` bigint NOT NULL DEFAULT 0 COMMENT '借方发生额累计（分）',
  `credit_total_fen` bigint NOT NULL DEFAULT 0 COMMENT '贷方发生额累计（分）',
  `balance_fen` bigint NOT NULL DEFAULT 0 COMMENT '余额（分，按科目余额方向为正：资产=借-贷 负债=贷-借）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted_flag` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已删除',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_subject_payee`(`subject_code`, `payee_account_no`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '记账账户（复式记账）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- 2. ledger_voucher 记账凭证（一笔资金业务一条凭证，借贷两条分录见 ledger_entry）
--    uk_biz 保证记账幂等：同一业务单号（支付/退款）只记一次账
--    biz_time 用渠道侧交易时间（回调携带），保证与渠道账单的按日对账口径一致
-- ----------------------------
CREATE TABLE IF NOT EXISTS `ledger_voucher` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `voucher_no` varchar(40) NOT NULL COMMENT '凭证号',
  `biz_type` tinyint NOT NULL COMMENT '业务类型：1-支付入账 2-退款出账',
  `biz_no` varchar(32) NOT NULL COMMENT '业务单号（支付=订单号；退款=退款单号）',
  `order_no` varchar(32) NOT NULL COMMENT '关联订单号',
  `payee_account_no` varchar(64) NOT NULL COMMENT '收款商户号',
  `amount_fen` int NOT NULL COMMENT '金额（分）',
  `channel_order_no` varchar(64) NULL COMMENT '渠道单号（支付=渠道支付单号；退款=渠道退款单号）',
  `biz_time` datetime NOT NULL COMMENT '业务发生时间（渠道侧交易时间）',
  `remark` varchar(255) NULL COMMENT '备注',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted_flag` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已删除',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_voucher_no`(`voucher_no`) USING BTREE,
  UNIQUE KEY `uk_biz`(`biz_type`, `biz_no`) USING BTREE,
  KEY `idx_biz_time`(`biz_time`) USING BTREE,
  KEY `idx_payee_time`(`payee_account_no`, `biz_time`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '记账凭证（复式记账）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- 3. ledger_entry 记账分录（凭证内借方合计 = 贷方合计，记账时校验）
-- ----------------------------
CREATE TABLE IF NOT EXISTS `ledger_entry` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `voucher_id` bigint NOT NULL COMMENT '凭证id',
  `voucher_no` varchar(40) NOT NULL COMMENT '凭证号',
  `account_id` bigint NOT NULL COMMENT '记账账户id',
  `subject_code` varchar(32) NOT NULL COMMENT '科目代码',
  `payee_account_no` varchar(64) NOT NULL COMMENT '收款商户号',
  `direction` tinyint NOT NULL COMMENT '方向：1-借 2-贷',
  `amount_fen` int NOT NULL COMMENT '金额（分）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted_flag` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_voucher_id`(`voucher_id`) USING BTREE,
  KEY `idx_account_id`(`account_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '记账分录（复式记账）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- 4. channel_bill 渠道账单流水（渠道侧账本，对账的"渠道账"）
--    Mock 渠道受理支付/退款成功时写入（渠道流水号唯一，防重复记账）；
--    真实渠道对接时，downloadBill 改为下载渠道对账单文件后导入本表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `channel_bill` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_no` varchar(64) NOT NULL COMMENT '渠道流水号（支付=MOCKPAY+订单号；退款=MOCKRF+退款单号）',
  `biz_type` tinyint NOT NULL COMMENT '业务类型：1-支付 2-退款',
  `biz_no` varchar(32) NOT NULL COMMENT '商户单号（支付=订单号；退款=退款单号）',
  `payee_account_no` varchar(64) NOT NULL COMMENT '收款商户号',
  `amount_fen` int NOT NULL COMMENT '金额（分）',
  `channel` varchar(32) NOT NULL COMMENT '渠道标识',
  `trade_time` datetime NOT NULL COMMENT '渠道侧交易完成时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted_flag` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已删除',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_bill_no`(`bill_no`) USING BTREE,
  KEY `idx_trade_time`(`trade_time`) USING BTREE,
  KEY `idx_biz`(`biz_type`, `biz_no`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '渠道账单流水（渠道侧账本）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- 5. recon_batch 对账批次（每次触发一次对账生成一个批次，允许补对同一日期）
-- ----------------------------
CREATE TABLE IF NOT EXISTS `recon_batch` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_no` varchar(40) NOT NULL COMMENT '批次号',
  `channel` varchar(32) NOT NULL COMMENT '对账渠道',
  `bill_date` date NOT NULL COMMENT '对账日期（渠道账单日）',
  `platform_count` int NOT NULL DEFAULT 0 COMMENT '平台账笔数',
  `platform_amount_fen` bigint NOT NULL DEFAULT 0 COMMENT '平台账金额合计（分）',
  `channel_count` int NOT NULL DEFAULT 0 COMMENT '渠道账笔数',
  `channel_amount_fen` bigint NOT NULL DEFAULT 0 COMMENT '渠道账金额合计（分）',
  `diff_count` int NOT NULL DEFAULT 0 COMMENT '差异笔数',
  `status` tinyint NOT NULL COMMENT '状态：1-对平 2-有差异 3-差异已处理',
  `run_type` tinyint NOT NULL COMMENT '触发方式：1-定时任务 2-管理端手动',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted_flag` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已删除',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_batch_no`(`batch_no`) USING BTREE,
  KEY `idx_bill_date`(`bill_date`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '对账批次' ROW_FORMAT = Dynamic;

-- ----------------------------
-- 6. recon_diff 对账差异明细（人工处理闭环：已处理/已忽略 + 备注留痕）
-- ----------------------------
CREATE TABLE IF NOT EXISTS `recon_diff` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_id` bigint NOT NULL COMMENT '批次id',
  `batch_no` varchar(40) NOT NULL COMMENT '批次号',
  `bill_date` date NOT NULL COMMENT '对账日期',
  `diff_type` tinyint NOT NULL COMMENT '差异类型：1-渠道有平台无 2-平台有渠道无 3-金额不一致 4-收款商户号不一致',
  `biz_type` tinyint NOT NULL COMMENT '业务类型：1-支付 2-退款',
  `biz_no` varchar(32) NOT NULL COMMENT '业务单号',
  `platform_amount_fen` int NULL COMMENT '平台金额（分）',
  `channel_amount_fen` int NULL COMMENT '渠道金额（分）',
  `platform_payee_no` varchar(64) NULL COMMENT '平台收款商户号',
  `channel_payee_no` varchar(64) NULL COMMENT '渠道收款商户号',
  `channel_bill_no` varchar(64) NULL COMMENT '渠道流水号',
  `handle_status` tinyint NOT NULL DEFAULT 0 COMMENT '处理状态：0-待处理 1-已处理 2-已忽略',
  `handle_remark` varchar(255) NULL COMMENT '处理备注',
  `handle_time` datetime NULL COMMENT '处理时间',
  `handle_by` bigint NULL COMMENT '处理人（管理端用户id）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted_flag` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_batch_id`(`batch_id`) USING BTREE,
  KEY `idx_handle_status`(`handle_status`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '对账差异明细' ROW_FORMAT = Dynamic;

-- ----------------------------
-- 7. 菜单与权限（账务查询 / 对账管理）
-- ----------------------------
INSERT INTO t_menu ( menu_name, menu_type, parent_id, path, component, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, create_user_id )
VALUES ( '账务查询', 2, 301, '/ledger/list', '/business/funcampus/ledger/ledger-list.vue', false, false, true, false, 1, 1 );

SET @ledger_menu_id = NULL;
SELECT t_menu.menu_id INTO @ledger_menu_id FROM t_menu WHERE t_menu.menu_name = '账务查询' AND t_menu.parent_id = 301 AND t_menu.deleted_flag = 0;

INSERT INTO t_menu ( menu_name, menu_type, parent_id, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, api_perms, web_perms, context_menu_id, create_user_id )
VALUES ( '查询', 3, @ledger_menu_id, false, false, true, false, 1, 'ledger:query', 'ledger:query', @ledger_menu_id, 1 );

UPDATE t_menu SET sort = 240 WHERE menu_name = '账务查询' AND parent_id = 301 AND deleted_flag = 0;

INSERT INTO t_menu ( menu_name, menu_type, parent_id, path, component, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, create_user_id )
VALUES ( '对账管理', 2, 301, '/recon/list', '/business/funcampus/recon/recon-list.vue', false, false, true, false, 1, 1 );

SET @recon_menu_id = NULL;
SELECT t_menu.menu_id INTO @recon_menu_id FROM t_menu WHERE t_menu.menu_name = '对账管理' AND t_menu.parent_id = 301 AND t_menu.deleted_flag = 0;

INSERT INTO t_menu ( menu_name, menu_type, parent_id, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, api_perms, web_perms, context_menu_id, create_user_id )
VALUES ( '查询', 3, @recon_menu_id, false, false, true, false, 1, 'recon:query', 'recon:query', @recon_menu_id, 1 );

INSERT INTO t_menu ( menu_name, menu_type, parent_id, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, api_perms, web_perms, context_menu_id, create_user_id )
VALUES ( '执行对账', 3, @recon_menu_id, false, false, true, false, 1, 'recon:run', 'recon:run', @recon_menu_id, 1 );

INSERT INTO t_menu ( menu_name, menu_type, parent_id, frame_flag, cache_flag, visible_flag, disabled_flag, perms_type, api_perms, web_perms, context_menu_id, create_user_id )
VALUES ( '差异处理', 3, @recon_menu_id, false, false, true, false, 1, 'recon:handle', 'recon:handle', @recon_menu_id, 1 );

UPDATE t_menu SET sort = 250 WHERE menu_name = '对账管理' AND parent_id = 301 AND deleted_flag = 0;

-- 菜单与按钮权限关联到角色（1-admin 管理端管理员；2-organization 组织账号），否则菜单不显示、接口无权限
INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
VALUES ( 1, @ledger_menu_id, NOW(), NOW() ), ( 2, @ledger_menu_id, NOW(), NOW() );

INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
SELECT 1, t_menu.menu_id, NOW(), NOW() FROM t_menu WHERE t_menu.parent_id = @ledger_menu_id AND t_menu.deleted_flag = 0;

INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
SELECT 2, t_menu.menu_id, NOW(), NOW() FROM t_menu WHERE t_menu.parent_id = @ledger_menu_id AND t_menu.deleted_flag = 0;

INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
VALUES ( 1, @recon_menu_id, NOW(), NOW() ), ( 2, @recon_menu_id, NOW(), NOW() );

INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
SELECT 1, t_menu.menu_id, NOW(), NOW() FROM t_menu WHERE t_menu.parent_id = @recon_menu_id AND t_menu.deleted_flag = 0;

INSERT INTO t_role_menu ( role_id, menu_id, create_time, update_time )
SELECT 2, t_menu.menu_id, NOW(), NOW() FROM t_menu WHERE t_menu.parent_id = @recon_menu_id AND t_menu.deleted_flag = 0;

-- ----------------------------
-- 8. 对账任务注册（每日 03:00 对昨日账）
--    平台账与渠道账逐笔核对，差异落 recon_diff 供管理端处理；
--    管理端也可在「对账管理」页手动指定日期补对
-- ----------------------------
DELETE FROM `t_smart_job` WHERE `job_class` = 'com.akkkka.module.support.pay.job.LedgerReconJob';
INSERT INTO `t_smart_job`
  (`job_name`, `job_class`, `trigger_type`, `trigger_value`, `enabled_flag`, `param`, `sort`, `remark`, `deleted_flag`, `update_name`, `create_time`, `update_time`)
VALUES
  ('渠道对账', 'com.akkkka.module.support.pay.job.LedgerReconJob', 'cron', '0 0 3 * * *', 1, NULL, 4,
   '每日凌晨对昨日平台账（ledger_voucher）与渠道账单（channel_bill）逐笔核对，差异落库供管理端处理', 0, '管理员', NOW(), NOW());
