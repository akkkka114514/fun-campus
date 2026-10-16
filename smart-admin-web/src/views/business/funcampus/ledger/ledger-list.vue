<!--
  * 账务查询（管理端）：账户试算平衡 + 记账凭证流水 + 凭证借贷分录明细
  *
  * @Author:    akkkka114514
  * @Date:      2026-10-16 10:00:00
  * @Copyright  akkkka114514
-->
<template>
    <!---------- 账户试算平衡卡片 begin ----------->
    <a-card size="small" :bordered="false" :hoverable="true" class="ledger-summary-card">
        <a-row :gutter="16" align="middle">
            <a-col :span="5">
                <a-statistic title="渠道在途资金合计（资产）" :value="fen2yuan(summary.assetTotalFen)" :precision="2" prefix="¥" />
            </a-col>
            <a-col :span="5">
                <a-statistic title="主体待结算合计（负债）" :value="fen2yuan(summary.liabilityTotalFen)" :precision="2" prefix="¥" />
            </a-col>
            <a-col :span="5">
                <a-statistic title="记账账户数" :value="summary.accounts.length" />
            </a-col>
            <a-col :span="9">
                <a-tag :color="summary.balanced ? 'green' : 'red'" class="ledger-balanced-tag">
                    {{ summary.balanced ? '试算平衡' : '试算不平衡' }}
                </a-tag>
                <span class="ledger-summary-tip">每笔凭证借贷相等 ⇒ 资产合计 = 负债合计；账户按「科目 × 收款商户号」自动开户</span>
                <a-alert v-if="summary.balanced === false" type="warning" show-icon class="ledger-unbalanced-alert" message="试算不平衡：资产合计与负债合计不相等，请检查账务数据（漏记分录/余额异常）" />
            </a-col>
        </a-row>
        <a-table
            size="small"
            class="ledger-account-table"
            :dataSource="summary.accounts"
            :columns="accountColumns"
            :rowKey="(record) => record.id"
            bordered
            :pagination="false"
        >
            <template #bodyCell="{ record, column }">
                <template v-if="column.dataIndex === 'debitTotalFen'">
                    {{ formatAmount(record.debitTotalFen) }}
                </template>
                <template v-if="column.dataIndex === 'creditTotalFen'">
                    {{ formatAmount(record.creditTotalFen) }}
                </template>
                <template v-if="column.dataIndex === 'balanceFen'">
                    {{ formatAmount(record.balanceFen) }}
                </template>
            </template>
        </a-table>
    </a-card>
    <!---------- 账户试算平衡卡片 end ----------->

    <!---------- 查询表单form begin ----------->
    <a-form class="smart-query-form">
        <a-row class="smart-query-form-row">
            <a-form-item label="业务类型" class="smart-query-form-item">
                <a-select style="width: 130px" v-model:value="queryForm.bizType" placeholder="全部" allowClear :options="bizTypeOptions" />
            </a-form-item>
            <a-form-item label="业务单号" class="smart-query-form-item">
                <a-input style="width: 200px" v-model:value="queryForm.bizNo" placeholder="订单号 / 退款单号" @pressEnter="onSearch" />
            </a-form-item>
            <a-form-item label="订单号" class="smart-query-form-item">
                <a-input style="width: 200px" v-model:value="queryForm.orderNo" placeholder="关联订单号" @pressEnter="onSearch" />
            </a-form-item>
            <a-form-item label="收款商户号" class="smart-query-form-item">
                <a-input style="width: 160px" v-model:value="queryForm.payeeAccountNo" placeholder="商户号" @pressEnter="onSearch" />
            </a-form-item>
            <a-form-item label="业务时间" class="smart-query-form-item">
                <a-range-picker v-model:value="queryForm.bizTime" :presets="defaultTimeRanges" style="width: 240px" @change="onChangeBizTime" />
            </a-form-item>
            <a-form-item class="smart-query-form-item">
                <a-button type="primary" @click="onSearch">
                    <template #icon>
                        <SearchOutlined />
                    </template>
                    查询
                </a-button>
                <a-button @click="resetQuery" class="smart-margin-left10">
                    <template #icon>
                        <ReloadOutlined />
                    </template>
                    重置
                </a-button>
            </a-form-item>
        </a-row>
    </a-form>
    <!---------- 查询表单form end ----------->

    <a-card size="small" :bordered="false" :hoverable="true">
        <!---------- 表格操作行 begin ----------->
        <a-row class="smart-table-btn-block">
            <div class="smart-table-operate-block">
                <span>账随资金动：支付成功回调入账后记「借渠道在途、贷主体待结算」，退款成功反向冲销；凭证按渠道交易时间归账</span>
            </div>
            <div class="smart-table-setting-block">
                <TableOperator v-model="columns" :tableId="null" :refresh="queryData" />
            </div>
        </a-row>
        <!---------- 表格操作行 end ----------->

        <!---------- 表格 begin ----------->
        <a-table
            size="small"
            :scroll="{ y: 640 }"
            :dataSource="tableData"
            :columns="columns"
            :rowKey="(record) => record.id"
            bordered
            :loading="tableLoading"
            :pagination="false"
        >
            <template #bodyCell="{ record, column }">
                <template v-if="column.dataIndex === 'bizType'">
                    <a-tag :color="bizTypeTagColor(record.bizType)">{{ record.bizTypeName || '—' }}</a-tag>
                </template>
                <template v-if="column.dataIndex === 'amountFen'">
                    {{ formatAmount(record.amountFen) }}
                </template>
                <template v-if="column.dataIndex === 'action'">
                    <div class="smart-table-operate">
                        <a-button @click="openDetail(record)" type="link">详情</a-button>
                    </div>
                </template>
            </template>
        </a-table>
        <!---------- 表格 end ----------->

        <div class="smart-query-table-page">
            <a-pagination
                showSizeChanger
                showQuickJumper
                show-less-items
                :pageSizeOptions="PAGE_SIZE_OPTIONS"
                :defaultPageSize="queryForm.pageSize"
                v-model:current="queryForm.pageNum"
                v-model:pageSize="queryForm.pageSize"
                :total="total"
                @change="queryData"
                @showSizeChange="queryData"
                :show-total="(total) => `共${total}条`"
            />
        </div>
    </a-card>

    <!---------- 凭证详情弹窗 begin ----------->
    <a-modal v-model:open="detailModalVisible" title="记账凭证详情" :width="760" :footer="null">
        <a-descriptions bordered size="small" :column="2">
            <a-descriptions-item label="凭证号" :span="2">{{ currentDetail.voucher.voucherNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="业务类型">
                <a-tag :color="bizTypeTagColor(currentDetail.voucher.bizType)">{{ currentDetail.voucher.bizTypeName || '—' }}</a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="金额">{{ formatAmount(currentDetail.voucher.amountFen) }}</a-descriptions-item>
            <a-descriptions-item label="业务单号" :span="2">{{ currentDetail.voucher.bizNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="订单号" :span="2">{{ currentDetail.voucher.orderNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="收款商户号">{{ currentDetail.voucher.payeeAccountNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="渠道单号">{{ currentDetail.voucher.channelOrderNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="业务时间" :span="2">{{ currentDetail.voucher.bizTime || '—' }}</a-descriptions-item>
            <a-descriptions-item label="备注" :span="2">{{ currentDetail.voucher.remark || '—' }}</a-descriptions-item>
        </a-descriptions>

        <a-divider orientation="left" class="ledger-entry-divider">
            借贷分录
            <a-tag v-if="detailBalanced" color="green" class="ledger-entry-tag">借贷平衡</a-tag>
            <a-tag v-else color="red" class="ledger-entry-tag">借贷不平衡</a-tag>
        </a-divider>
        <a-table
            size="small"
            :dataSource="currentDetail.entries"
            :columns="entryColumns"
            :rowKey="(record) => record.id"
            bordered
            :pagination="false"
        >
            <template #bodyCell="{ record, column }">
                <template v-if="column.dataIndex === 'direction'">
                    <a-tag :color="record.direction === 1 ? 'blue' : 'purple'">{{ record.directionName || '—' }}</a-tag>
                </template>
                <template v-if="column.dataIndex === 'amountFen'">
                    {{ formatAmount(record.amountFen) }}
                </template>
            </template>
        </a-table>
        <div class="ledger-entry-total">
            借方合计：{{ formatAmount(detailDebitTotal) }}　|　贷方合计：{{ formatAmount(detailCreditTotal) }}
        </div>
    </a-modal>
    <!---------- 凭证详情弹窗 end ----------->
</template>
<script setup>
    import { reactive, ref, computed, onMounted } from 'vue';
    import { ledgerApi } from '/@/api/business/funcampus/ledger-api';
    import { defaultTimeRanges } from '/@/lib/default-time-ranges';
    import { PAGE_SIZE_OPTIONS } from '/src/constants/common-const';
    import { smartSentry } from '/src/lib/smart-sentry';
    import TableOperator from '/src/components/support/table-operator/index.vue';

    // 业务类型：1-支付入账 2-退款出账
    const bizTypeOptions = [
        { label: '支付入账', value: 1 },
        { label: '退款出账', value: 2 },
    ];

    const BIZ_TYPE_TAG_COLOR = { 1: 'green', 2: 'orange' };

    function bizTypeTagColor(bizType) {
        return BIZ_TYPE_TAG_COLOR[bizType] || 'default';
    }

    // 金额分转元展示
    function formatAmount(amountFen) {
        if (amountFen == null) {
            return '—';
        }
        return '¥' + (amountFen / 100).toFixed(2);
    }

    // 分转元数值（统计卡片用）
    function fen2yuan(amountFen) {
        return amountFen == null ? 0 : amountFen / 100;
    }

    // ---------------------------- 账户试算平衡 ----------------------------

    const summary = ref({ accounts: [], assetTotalFen: 0, liabilityTotalFen: 0, balanced: true });

    const accountColumns = ref([
        { title: '科目', dataIndex: 'subjectName', width: 130 },
        { title: '余额方向', dataIndex: 'balanceDirectionName', width: 90 },
        { title: '收款商户号', dataIndex: 'payeeAccountNo', width: 150 },
        { title: '借方发生额', dataIndex: 'debitTotalFen', width: 120 },
        { title: '贷方发生额', dataIndex: 'creditTotalFen', width: 120 },
        { title: '余额（按方向）', dataIndex: 'balanceFen', width: 120 },
    ]);

    async function loadSummary() {
        try {
            const res = await ledgerApi.accountSummary();
            summary.value = res.data || { accounts: [], assetTotalFen: 0, liabilityTotalFen: 0, balanced: true };
        } catch (e) {
            smartSentry.captureError(e);
        }
    }

    // ---------------------------- 凭证查询 ----------------------------

    const columns = ref([
        { title: '凭证号', dataIndex: 'voucherNo', ellipsis: true, width: 200 },
        { title: '业务类型', dataIndex: 'bizType', width: 100 },
        { title: '业务单号', dataIndex: 'bizNo', ellipsis: true, width: 200 },
        { title: '订单号', dataIndex: 'orderNo', ellipsis: true, width: 200 },
        { title: '收款商户号', dataIndex: 'payeeAccountNo', width: 140 },
        { title: '金额', dataIndex: 'amountFen', width: 100 },
        { title: '渠道单号', dataIndex: 'channelOrderNo', ellipsis: true, width: 180 },
        { title: '业务时间', dataIndex: 'bizTime', width: 160 },
        { title: '操作', dataIndex: 'action', fixed: 'right', width: 80 },
    ]);

    const queryFormState = {
        bizType: undefined, // 业务类型：1-支付入账 2-退款出账
        bizNo: undefined, // 业务单号（订单号/退款单号，精确匹配）
        orderNo: undefined, // 关联订单号（精确匹配）
        payeeAccountNo: undefined, // 收款商户号
        bizTime: undefined, // 业务时间范围（日期选择器展示用）
        beginBizTime: undefined, // 业务时间起（含时分秒）
        endBizTime: undefined, // 业务时间止（含时分秒）
        pageNum: 1,
        pageSize: 10,
    };
    // 查询表单form
    const queryForm = reactive({ ...queryFormState });
    // 表格加载loading
    const tableLoading = ref(false);
    // 表格数据
    const tableData = ref([]);
    // 总数
    const total = ref(0);

    // 重置查询条件
    function resetQuery() {
        let pageSize = queryForm.pageSize;
        Object.assign(queryForm, queryFormState);
        queryForm.pageSize = pageSize;
        queryData();
    }

    // 搜索
    function onSearch() {
        queryForm.pageNum = 1;
        queryData();
    }

    // 时间范围选择：后端 LocalDateTime 需完整格式 yyyy-MM-dd HH:mm:ss
    function onChangeBizTime(dates, dateStrings) {
        queryForm.beginBizTime = dateStrings && dateStrings[0] ? `${dateStrings[0]} 00:00:00` : undefined;
        queryForm.endBizTime = dateStrings && dateStrings[1] ? `${dateStrings[1]} 23:59:59` : undefined;
    }

    // 查询数据
    async function queryData() {
        tableLoading.value = true;
        try {
            let queryResult = await ledgerApi.voucherQueryPage(queryForm);
            tableData.value = queryResult.data.list;
            total.value = queryResult.data.total;
        } catch (e) {
            smartSentry.captureError(e);
        } finally {
            tableLoading.value = false;
        }
    }

    onMounted(() => {
        loadSummary();
        queryData();
    });

    // ---------------------------- 凭证详情弹窗 ----------------------------

    // 当前凭证详情（凭证头 + 借贷分录）
    const currentDetail = ref({ voucher: {}, entries: [] });
    // 弹窗可见性
    const detailModalVisible = ref(false);

    const entryColumns = ref([
        { title: '方向', dataIndex: 'direction', width: 80 },
        { title: '科目', dataIndex: 'subjectName', width: 150 },
        { title: '收款商户号', dataIndex: 'payeeAccountNo', width: 160 },
        { title: '金额', dataIndex: 'amountFen', width: 110 },
    ]);

    // 借贷合计（详情弹窗底部核对借贷平衡）
    const detailDebitTotal = computed(() =>
        (currentDetail.value.entries || []).filter((e) => e.direction === 1).reduce((sum, e) => sum + (e.amountFen || 0), 0)
    );
    const detailCreditTotal = computed(() =>
        (currentDetail.value.entries || []).filter((e) => e.direction === 2).reduce((sum, e) => sum + (e.amountFen || 0), 0)
    );
    const detailBalanced = computed(() => detailDebitTotal.value > 0 && detailDebitTotal.value === detailCreditTotal.value);

    // 打开详情：拉取凭证头 + 借贷分录
    async function openDetail(record) {
        currentDetail.value = { voucher: { ...record }, entries: [] };
        detailModalVisible.value = true;
        try {
            const res = await ledgerApi.voucherDetail(record.id);
            currentDetail.value = res.data;
        } catch (e) {
            smartSentry.captureError(e);
        }
    }
</script>

<style lang="less" scoped>
    .ledger-summary-card {
        margin-bottom: 12px;
    }

    .ledger-account-table {
        margin-top: 12px;
    }

    .ledger-balanced-tag {
        font-size: 14px;
        padding: 2px 10px;
    }

    .ledger-summary-tip {
        color: rgba(0, 0, 0, 0.45);
        font-size: 12px;
    }

    .ledger-unbalanced-alert {
        margin-top: 8px;
    }

    .ledger-entry-divider {
        margin: 16px 0 12px;
        color: rgba(0, 0, 0, 0.85);
        font-weight: 500;
    }

    .ledger-entry-tag {
        margin-left: 8px;
    }

    .ledger-entry-total {
        margin-top: 10px;
        text-align: right;
        color: rgba(0, 0, 0, 0.65);
    }
</style>
