<!--
  * 打款管理（管理端）：打款单列表 + 手动发起打款（补打/提前结算）
  *
  * 每日 04:00 定时任务自动结算各主体可结算余额（在 03:00 对账之后，基于可信余额）；
  * 本页「发起打款」为兜底入口：选主体（展示可结算上限）→ 金额不填=全额；
  * 打款结果以渠道异步回调为准，成功后自动记账（借主体待结算/贷渠道在途），资金闭环
  *
  * @Author:    akkkka114514
  * @Date:      2026-10-16 10:00:00
  * @Copyright  akkkka114514
-->
<template>
    <!---------- 查询表单form begin ----------->
    <a-form class="smart-query-form">
        <a-row class="smart-query-form-row">
            <a-form-item label="打款单号" class="smart-query-form-item">
                <a-input style="width: 200px" v-model:value="queryForm.payoutNo" placeholder="精确匹配" @pressEnter="onSearch" />
            </a-form-item>
            <a-form-item label="收款商户号" class="smart-query-form-item">
                <a-input style="width: 200px" v-model:value="queryForm.payeeAccountNo" placeholder="精确匹配" @pressEnter="onSearch" />
            </a-form-item>
            <a-form-item label="状态" class="smart-query-form-item">
                <a-select style="width: 130px" v-model:value="queryForm.status" placeholder="全部" allowClear :options="statusOptions" />
            </a-form-item>
            <a-form-item label="触发方式" class="smart-query-form-item">
                <a-select style="width: 130px" v-model:value="queryForm.runType" placeholder="全部" allowClear :options="runTypeOptions" />
            </a-form-item>
            <a-form-item label="发起时间" class="smart-query-form-item">
                <a-range-picker v-model:value="queryForm.createTime" :presets="defaultTimeRanges" style="width: 240px" @change="onChangeCreateTime" />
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
                <a-button type="primary" size="small" @click="openRunModal" v-privilege="'payout:run'">
                    <template #icon>
                        <SendOutlined />
                    </template>
                    发起打款
                </a-button>
                <span class="smart-margin-left10">每日 04:00 定时自动结算（对账后基于可信余额）；此处可手动补打/提前结算，打款成功自动入账</span>
            </div>
            <div class="smart-table-setting-block">
                <TableOperator v-model="columns" :tableId="null" :refresh="queryData" />
            </div>
        </a-row>
        <!---------- 表格操作行 end ----------->

        <!---------- 打款单表格 begin ----------->
        <a-table
            size="small"
            :scroll="{ y: 700 }"
            :dataSource="tableData"
            :columns="columns"
            :rowKey="(record) => record.id"
            bordered
            :loading="tableLoading"
            :pagination="false"
        >
            <template #bodyCell="{ record, column }">
                <template v-if="column.dataIndex === 'payeeName'">
                    {{ record.payeeName || '—' }}
                </template>
                <template v-if="column.dataIndex === 'amountFen'">
                    {{ formatAmount(record.amountFen) }}
                </template>
                <template v-if="column.dataIndex === 'status'">
                    <a-tag :color="statusTagColor(record.status)">{{ record.statusName || '—' }}</a-tag>
                </template>
                <template v-if="column.dataIndex === 'channelPayoutNo'">
                    {{ record.channelPayoutNo || '—' }}
                </template>
                <template v-if="column.dataIndex === 'failReason'">
                    <span :title="record.failReason">{{ record.failReason || '—' }}</span>
                </template>
                <template v-if="column.dataIndex === 'finishTime'">
                    {{ record.finishTime || '—' }}
                </template>
            </template>
        </a-table>
        <!---------- 打款单表格 end ----------->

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

    <!---------- 发起打款弹窗 begin ----------->
    <a-modal
        v-model:open="runModalVisible"
        title="发起打款（结算出款）"
        :confirm-loading="runLoading"
        okText="确认打款"
        :width="560"
        @ok="submitRun"
    >
        <a-alert
            type="info"
            show-icon
            class="payout-run-alert"
            message="打款结果以渠道异步回调为准：受理后打款单进入「打款中」，成功后自动记账入账（借主体待结算/贷渠道在途），失败则释放可重新发起"
        />
        <a-form layout="vertical">
            <a-form-item label="收款主体（可结算余额 = 已支付 - 已退款 - 已打款）" required>
                <a-select
                    v-model:value="runForm.payeeAccountNo"
                    placeholder="请选择要打款的主体"
                    :loading="balanceLoading"
                    :options="payeeOptions"
                    :notFoundContent="balanceLoading ? '加载中…' : '暂无可打款主体（余额为零或已有打款中单据）'"
                />
            </a-form-item>
            <a-form-item label="打款金额（元，不填=按可结算余额全额打款）">
                <a-input-number
                    v-model:value="runForm.amountYuan"
                    style="width: 100%"
                    :min="0.01"
                    :precision="2"
                    :max="maxAmountYuan"
                    placeholder="留空 = 全额打款"
                />
                <div class="payout-run-tip" v-if="selectedBalance">
                    可结算余额：{{ formatAmount(selectedBalance.balanceFen) }}，最多可打 {{ maxAmountYuan }} 元
                </div>
            </a-form-item>
        </a-form>
    </a-modal>
    <!---------- 发起打款弹窗 end ----------->
</template>
<script setup>
    import { reactive, ref, computed, onMounted } from 'vue';
    import { message } from 'ant-design-vue';
    import { payoutApi } from '/@/api/business/funcampus/payout-api';
    import { defaultTimeRanges } from '/@/lib/default-time-ranges';
    import { PAGE_SIZE_OPTIONS } from '/src/constants/common-const';
    import { smartSentry } from '/src/lib/smart-sentry';
    import TableOperator from '/src/components/support/table-operator/index.vue';

    // 状态：1-打款中 2-打款成功 3-打款失败
    const statusOptions = [
        { label: '打款中', value: 1 },
        { label: '打款成功', value: 2 },
        { label: '打款失败', value: 3 },
    ];

    // 触发方式：1-定时任务 2-管理端手动
    const runTypeOptions = [
        { label: '定时任务', value: 1 },
        { label: '管理端手动', value: 2 },
    ];

    const STATUS_TAG_COLOR = { 1: 'processing', 2: 'green', 3: 'red' };

    function statusTagColor(status) {
        return STATUS_TAG_COLOR[status] || 'default';
    }

    // 金额分转元展示
    function formatAmount(amountFen) {
        if (amountFen == null) {
            return '—';
        }
        return '¥' + (amountFen / 100).toFixed(2);
    }

    // ---------------------------- 查询数据表单和方法 ----------------------------

    const columns = ref([
        { title: '打款单号', dataIndex: 'payoutNo', ellipsis: true, width: 200 },
        { title: '收款主体', dataIndex: 'payeeName', width: 150 },
        { title: '收款商户号', dataIndex: 'payeeAccountNo', ellipsis: true, width: 180 },
        { title: '打款金额', dataIndex: 'amountFen', width: 110 },
        { title: '状态', dataIndex: 'status', width: 100 },
        { title: '渠道打款单号', dataIndex: 'channelPayoutNo', ellipsis: true, width: 190 },
        { title: '触发方式', dataIndex: 'runTypeName', width: 100 },
        { title: '失败原因', dataIndex: 'failReason', ellipsis: true, width: 200 },
        { title: '打款完成时间', dataIndex: 'finishTime', width: 170 },
        { title: '发起时间', dataIndex: 'createTime', width: 170 },
    ]);

    const queryFormState = {
        payoutNo: undefined, // 打款单号（精确匹配）
        payeeAccountNo: undefined, // 收款商户号（精确匹配）
        status: undefined, // 状态：1-打款中 2-打款成功 3-打款失败
        runType: undefined, // 触发方式：1-定时任务 2-管理端手动
        createTime: undefined, // 发起时间范围（日期选择器展示用）
        beginTime: undefined, // 发起时间起（含时分秒）
        endTime: undefined, // 发起时间止（含时分秒）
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
    function onChangeCreateTime(dates, dateStrings) {
        queryForm.beginTime = dateStrings && dateStrings[0] ? `${dateStrings[0]} 00:00:00` : undefined;
        queryForm.endTime = dateStrings && dateStrings[1] ? `${dateStrings[1]} 23:59:59` : undefined;
    }

    // 查询数据
    async function queryData() {
        tableLoading.value = true;
        try {
            let queryResult = await payoutApi.queryPage(queryForm);
            tableData.value = queryResult.data.list;
            total.value = queryResult.data.total;
        } catch (e) {
            smartSentry.captureError(e);
        } finally {
            tableLoading.value = false;
        }
    }

    onMounted(queryData);

    // ---------------------------- 发起打款 ----------------------------

    // 弹窗可见性
    const runModalVisible = ref(false);
    // 提交loading
    const runLoading = ref(false);
    // 余额列表加载loading
    const balanceLoading = ref(false);
    // 各主体可结算余额（发起弹窗下拉数据源）
    const balanceList = ref([]);
    // 发起表单：payeeAccountNo 必填；amountYuan 留空=全额
    const runForm = reactive({ payeeAccountNo: undefined, amountYuan: undefined });

    // 主体下拉：展示「主体名（商户号）可结算 ¥xx」，打款中主体禁选（在途互斥）
    const payeeOptions = computed(() =>
        balanceList.value.map((item) => ({
            label: `${item.payeeName || item.payeeAccountNo}（${item.payeeAccountNo}）可结算 ${formatAmount(item.balanceFen)}${item.processingFlag ? ' · 打款中' : ''}`,
            value: item.payeeAccountNo,
            disabled: !!item.processingFlag,
        }))
    );

    // 当前选中主体（用于金额上限校验与提示）
    const selectedBalance = computed(() => balanceList.value.find((item) => item.payeeAccountNo === runForm.payeeAccountNo));

    // 金额上限（元）：选中主体时限制为可结算余额，未选中时不限制（提交前必选主体）
    const maxAmountYuan = computed(() => (selectedBalance.value ? selectedBalance.value.balanceFen / 100 : undefined));

    // 打开弹窗：每次重新拉取余额（避免展示过期数据）
    async function openRunModal() {
        runForm.payeeAccountNo = undefined;
        runForm.amountYuan = undefined;
        runModalVisible.value = true;
        balanceLoading.value = true;
        try {
            let result = await payoutApi.payeeBalanceList();
            balanceList.value = result.data || [];
        } catch (e) {
            balanceList.value = [];
            smartSentry.captureError(e);
        } finally {
            balanceLoading.value = false;
        }
    }

    // 提交打款：金额（元）转分；不填=全额（后端以可结算余额兜底）
    async function submitRun() {
        if (!runForm.payeeAccountNo) {
            message.warning('请选择收款主体');
            return;
        }
        if (selectedBalance.value && runForm.amountYuan != null && runForm.amountYuan > maxAmountYuan.value) {
            message.warning(`打款金额不能超过可结算余额 ${formatAmount(selectedBalance.value.balanceFen)}`);
            return;
        }
        runLoading.value = true;
        try {
            await payoutApi.run({
                payeeAccountNo: runForm.payeeAccountNo,
                amountFen: runForm.amountYuan != null ? Math.round(runForm.amountYuan * 100) : undefined,
            });
            message.success('打款单已创建（打款中），渠道受理后由异步回调入账，请稍后刷新查看结果');
            runModalVisible.value = false;
            queryData();
        } catch (e) {
            smartSentry.captureError(e);
        } finally {
            runLoading.value = false;
        }
    }
</script>

<style lang="less" scoped>
    .payout-run-alert {
        margin-bottom: 12px;
    }

    .payout-run-tip {
        margin-top: 4px;
        color: rgba(0, 0, 0, 0.45);
        font-size: 12px;
    }
</style>
