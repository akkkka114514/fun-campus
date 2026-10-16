<!--
  * 对账管理（管理端）：手动补对 + 对账批次查询 + 差异处理闭环
  *
  * @Author:    akkkka114514
  * @Date:      2026-10-16 10:00:00
  * @Copyright  akkkka114514
-->
<template>
    <!---------- 手动对账 + 查询表单 begin ----------->
    <a-form class="smart-query-form">
        <a-row class="smart-query-form-row">
            <a-form-item label="对账日期" class="smart-query-form-item">
                <a-date-picker v-model:value="runDate" valueFormat="YYYY-MM-DD" :disabledDate="disableFutureDate" style="width: 160px" />
            </a-form-item>
            <a-form-item class="smart-query-form-item recon-run-item">
                <a-button type="primary" :loading="runLoading" @click="onRunManual" v-privilege="'recon:run'">
                    <template #icon>
                        <AuditOutlined />
                    </template>
                    执行对账
                </a-button>
                <span class="recon-run-tip">每日 03:00 定时对昨日账；此处可指定日期补对（同一日期可重复对账，每次生成独立批次）</span>
            </a-form-item>
        </a-row>
        <a-row class="smart-query-form-row">
            <a-form-item label="批次状态" class="smart-query-form-item">
                <a-select style="width: 140px" v-model:value="queryForm.status" placeholder="全部" allowClear :options="statusOptions" />
            </a-form-item>
            <a-form-item label="渠道" class="smart-query-form-item">
                <a-select style="width: 150px" v-model:value="queryForm.channel" placeholder="全部" allowClear :options="channelOptions" />
            </a-form-item>
            <a-form-item label="对账日期" class="smart-query-form-item">
                <a-range-picker v-model:value="queryForm.billDateRange" :presets="defaultTimeRanges" style="width: 240px" @change="onChangeBillDateRange" />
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
    <!---------- 手动对账 + 查询表单 end ----------->

    <a-card size="small" :bordered="false" :hoverable="true">
        <!---------- 表格操作行 begin ----------->
        <a-row class="smart-table-btn-block">
            <div class="smart-table-operate-block">
                <span>渠道账单 vs 平台凭证逐笔核对：渠道有平台无（补账）/ 平台有渠道无（排查）/ 金额不一致（资损）/ 商户号不一致（串户）</span>
            </div>
            <div class="smart-table-setting-block">
                <TableOperator v-model="columns" :tableId="null" :refresh="queryData" />
            </div>
        </a-row>
        <!---------- 表格操作行 end ----------->

        <!---------- 批次表格 begin ----------->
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
                <template v-if="column.dataIndex === 'channel'">
                    {{ channelName(record.channel) }}
                </template>
                <template v-if="column.dataIndex === 'platformAccount'">
                    {{ record.platformCount }} 笔 / {{ formatAmount(record.platformAmountFen) }}
                </template>
                <template v-if="column.dataIndex === 'channelAccount'">
                    {{ record.channelCount }} 笔 / {{ formatAmount(record.channelAmountFen) }}
                </template>
                <template v-if="column.dataIndex === 'diffCount'">
                    <span :class="{ 'recon-diff-count': record.diffCount > 0 }">{{ record.diffCount }}</span>
                </template>
                <template v-if="column.dataIndex === 'status'">
                    <a-tag :color="statusTagColor(record.status)">{{ record.statusName || '—' }}</a-tag>
                </template>
                <template v-if="column.dataIndex === 'action'">
                    <div class="smart-table-operate">
                        <a-button @click="openDiffModal(record)" type="link">
                            查看差异{{ record.diffCount > 0 ? `（${record.diffCount}）` : '' }}
                        </a-button>
                    </div>
                </template>
            </template>
        </a-table>
        <!---------- 批次表格 end ----------->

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

    <!---------- 差异明细弹窗 begin ----------->
    <a-modal v-model:open="diffModalVisible" :title="`差异明细（批次：${currentBatch.batchNo || '—'}）`" :width="1280" :footer="null">
        <a-form class="smart-query-form">
            <a-row class="smart-query-form-row">
                <a-form-item label="处理状态" class="smart-query-form-item">
                    <a-select style="width: 120px" v-model:value="diffQueryForm.handleStatus" placeholder="全部" allowClear :options="handleStatusOptions" />
                </a-form-item>
                <a-form-item label="差异类型" class="smart-query-form-item">
                    <a-select style="width: 170px" v-model:value="diffQueryForm.diffType" placeholder="全部" allowClear :options="diffTypeOptions" />
                </a-form-item>
                <a-form-item label="业务单号" class="smart-query-form-item">
                    <a-input style="width: 200px" v-model:value="diffQueryForm.bizNo" placeholder="订单号 / 退款单号" @pressEnter="queryDiffData" />
                </a-form-item>
                <a-form-item class="smart-query-form-item">
                    <a-button type="primary" size="small" @click="onDiffSearch">
                        <template #icon>
                            <SearchOutlined />
                        </template>
                        查询
                    </a-button>
                </a-form-item>
            </a-row>
        </a-form>

        <a-table
            size="small"
            :scroll="{ y: 420 }"
            :dataSource="diffTableData"
            :columns="diffColumns"
            :rowKey="(record) => record.id"
            bordered
            :loading="diffTableLoading"
            :pagination="false"
        >
            <template #bodyCell="{ record, column }">
                <template v-if="column.dataIndex === 'diffType'">
                    <a-tag :color="diffTypeTagColor(record.diffType)">{{ record.diffTypeName || '—' }}</a-tag>
                </template>
                <template v-if="column.dataIndex === 'bizType'">
                    <a-tag :color="record.bizType === 1 ? 'green' : 'orange'">{{ record.bizTypeName || '—' }}</a-tag>
                </template>
                <template v-if="column.dataIndex === 'platformAmountFen'">
                    {{ formatAmount(record.platformAmountFen) }}
                </template>
                <template v-if="column.dataIndex === 'channelAmountFen'">
                    {{ formatAmount(record.channelAmountFen) }}
                </template>
                <template v-if="column.dataIndex === 'handleStatus'">
                    <a-tag :color="handleStatusTagColor(record.handleStatus)">{{ record.handleStatusName || '—' }}</a-tag>
                </template>
                <template v-if="column.dataIndex === 'action'">
                    <div class="smart-table-operate">
                        <template v-if="record.handleStatus === 0">
                            <a-button type="link" @click="openHandleModal(record, 1)" v-privilege="'recon:handle'">已处理</a-button>
                            <a-button type="link" danger @click="openHandleModal(record, 2)" v-privilege="'recon:handle'">忽略</a-button>
                        </template>
                        <span v-else>—</span>
                    </div>
                </template>
            </template>
        </a-table>

        <div class="smart-query-table-page">
            <a-pagination
                showSizeChanger
                showQuickJumper
                show-less-items
                :pageSizeOptions="PAGE_SIZE_OPTIONS"
                :defaultPageSize="diffQueryForm.pageSize"
                v-model:current="diffQueryForm.pageNum"
                v-model:pageSize="diffQueryForm.pageSize"
                :total="diffTotal"
                @change="queryDiffData"
                @showSizeChange="queryDiffData"
                :show-total="(total) => `共${total}条`"
            />
        </div>
    </a-modal>
    <!---------- 差异明细弹窗 end ----------->

    <!---------- 差异处理弹窗 begin ----------->
    <a-modal
        v-model:open="handleModalVisible"
        :title="handleForm.handleStatus === 1 ? '标记差异已处理' : '忽略差异'"
        :confirm-loading="handleLoading"
        okText="提交"
        :width="520"
        @ok="submitHandle"
    >
        <a-descriptions bordered size="small" :column="1" class="recon-handle-desc">
            <a-descriptions-item label="业务单号">{{ currentDiff.bizNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="差异类型">{{ currentDiff.diffTypeName || '—' }}</a-descriptions-item>
            <a-descriptions-item label="平台/渠道金额">
                {{ formatAmount(currentDiff.platformAmountFen) }} / {{ formatAmount(currentDiff.channelAmountFen) }}
            </a-descriptions-item>
        </a-descriptions>
        <a-form layout="vertical">
            <a-form-item label="处理备注（必填留痕：处置说明 / 忽略原因）" required>
                <a-textarea v-model:value="handleForm.handleRemark" :rows="3" :maxlength="200" show-count placeholder="如：渠道有平台无，已核对渠道流水并线下补账" />
            </a-form-item>
        </a-form>
    </a-modal>
    <!---------- 差异处理弹窗 end ----------->
</template>
<script setup>
    import { reactive, ref, onMounted } from 'vue';
    import { message, Modal } from 'ant-design-vue';
    import dayjs from 'dayjs';
    import { reconApi } from '/@/api/business/funcampus/recon-api';
    import { defaultTimeRanges } from '/@/lib/default-time-ranges';
    import { PAGE_SIZE_OPTIONS } from '/src/constants/common-const';
    import { smartSentry } from '/src/lib/smart-sentry';
    import TableOperator from '/src/components/support/table-operator/index.vue';

    // 批次状态：1-对平 2-有差异 3-差异已处理
    const statusOptions = [
        { label: '对平', value: 1 },
        { label: '有差异', value: 2 },
        { label: '差异已处理', value: 3 },
    ];

    // 渠道标识（与后端 channelCode 一致）
    const channelOptions = [
        { label: 'Mock模拟渠道', value: 'mock' },
        { label: '微信', value: 'wechat' },
        { label: '支付宝', value: 'alipay' },
    ];
    const CHANNEL_NAME = { mock: 'Mock模拟渠道', wechat: '微信', alipay: '支付宝' };

    // 差异类型：1-渠道有平台无 2-平台有渠道无 3-金额不一致 4-收款商户号不一致
    const diffTypeOptions = [
        { label: '渠道有平台无', value: 1 },
        { label: '平台有渠道无', value: 2 },
        { label: '金额不一致', value: 3 },
        { label: '收款商户号不一致', value: 4 },
    ];

    // 差异处理状态：0-待处理 1-已处理 2-已忽略
    const handleStatusOptions = [
        { label: '待处理', value: 0 },
        { label: '已处理', value: 1 },
        { label: '已忽略', value: 2 },
    ];

    const STATUS_TAG_COLOR = { 1: 'green', 2: 'red', 3: 'blue' };
    const DIFF_TYPE_TAG_COLOR = { 1: 'red', 2: 'magenta', 3: 'volcano', 4: 'orange' };
    const HANDLE_STATUS_TAG_COLOR = { 0: 'orange', 1: 'green', 2: 'default' };

    function statusTagColor(status) {
        return STATUS_TAG_COLOR[status] || 'default';
    }

    function diffTypeTagColor(diffType) {
        return DIFF_TYPE_TAG_COLOR[diffType] || 'default';
    }

    function handleStatusTagColor(handleStatus) {
        return HANDLE_STATUS_TAG_COLOR[handleStatus] || 'default';
    }

    function channelName(channel) {
        return CHANNEL_NAME[channel] || channel || '—';
    }

    // 金额分转元展示
    function formatAmount(amountFen) {
        if (amountFen == null) {
            return '—';
        }
        return '¥' + (amountFen / 100).toFixed(2);
    }

    // ---------------------------- 手动对账 ----------------------------

    // 补对日期默认昨日（定时任务之外的兜底入口）
    const runDate = ref(dayjs().subtract(1, 'day').format('YYYY-MM-DD'));
    const runLoading = ref(false);

    // 后端不接受未来日期，前端直接禁选
    function disableFutureDate(current) {
        return current && current.isAfter(dayjs().endOf('day'));
    }

    function onRunManual() {
        if (!runDate.value) {
            message.warning('请选择对账日期');
            return;
        }
        Modal.confirm({
            title: '手动对账',
            content: `确认对 ${runDate.value} 的平台账与渠道账单执行逐笔核对？同一日期可重复对账（每次生成独立批次）。`,
            onOk: async () => {
                runLoading.value = true;
                try {
                    const res = await reconApi.runManual({ billDate: runDate.value });
                    const result = res.data;
                    message.success(
                        `对账完成：平台 ${result.platformCount} 笔 / 渠道 ${result.channelCount} 笔，差异 ${result.diffCount} 笔（${result.statusName}）`
                    );
                    queryData();
                } catch (e) {
                    smartSentry.captureError(e);
                } finally {
                    runLoading.value = false;
                }
            },
        });
    }

    // ---------------------------- 批次查询 ----------------------------

    const columns = ref([
        { title: '批次号', dataIndex: 'batchNo', ellipsis: true, width: 200 },
        { title: '渠道', dataIndex: 'channel', width: 120 },
        { title: '对账日期', dataIndex: 'billDate', width: 110 },
        { title: '平台账', dataIndex: 'platformAccount', width: 170 },
        { title: '渠道账', dataIndex: 'channelAccount', width: 170 },
        { title: '差异笔数', dataIndex: 'diffCount', width: 90 },
        { title: '状态', dataIndex: 'status', width: 110 },
        { title: '触发方式', dataIndex: 'runTypeName', width: 100 },
        { title: '创建时间', dataIndex: 'createTime', width: 160 },
        { title: '操作', dataIndex: 'action', fixed: 'right', width: 130 },
    ]);

    const queryFormState = {
        status: undefined, // 批次状态：1-对平 2-有差异 3-差异已处理
        channel: undefined, // 对账渠道
        billDateRange: undefined, // 对账日期范围（日期选择器展示用）
        beginDate: undefined, // 对账日期起
        endDate: undefined, // 对账日期止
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

    // 日期范围选择：后端 LocalDate 直接用 yyyy-MM-dd
    function onChangeBillDateRange(dates, dateStrings) {
        queryForm.beginDate = dateStrings && dateStrings[0] ? dateStrings[0] : undefined;
        queryForm.endDate = dateStrings && dateStrings[1] ? dateStrings[1] : undefined;
    }

    // 查询数据
    async function queryData() {
        tableLoading.value = true;
        try {
            let queryResult = await reconApi.batchQueryPage(queryForm);
            tableData.value = queryResult.data.list;
            total.value = queryResult.data.total;
        } catch (e) {
            smartSentry.captureError(e);
        } finally {
            tableLoading.value = false;
        }
    }

    onMounted(queryData);

    // ---------------------------- 差异明细弹窗 ----------------------------

    // 当前批次
    const currentBatch = ref({});
    // 弹窗可见性
    const diffModalVisible = ref(false);

    const diffColumns = ref([
        { title: '差异类型', dataIndex: 'diffType', width: 140 },
        { title: '业务类型', dataIndex: 'bizType', width: 100 },
        { title: '业务单号', dataIndex: 'bizNo', ellipsis: true, width: 190 },
        { title: '平台金额', dataIndex: 'platformAmountFen', width: 110 },
        { title: '渠道金额', dataIndex: 'channelAmountFen', width: 110 },
        { title: '平台商户号', dataIndex: 'platformPayeeNo', width: 130 },
        { title: '渠道商户号', dataIndex: 'channelPayeeNo', width: 130 },
        { title: '渠道流水号', dataIndex: 'channelBillNo', ellipsis: true, width: 170 },
        { title: '处理状态', dataIndex: 'handleStatus', width: 100 },
        { title: '处理备注', dataIndex: 'handleRemark', ellipsis: true, width: 160 },
        { title: '操作', dataIndex: 'action', fixed: 'right', width: 130 },
    ]);

    const diffQueryFormState = {
        batchId: undefined, // 批次id（按批次查看，必填）
        diffType: undefined, // 差异类型
        handleStatus: undefined, // 处理状态
        bizNo: undefined, // 业务单号（精确匹配）
        pageNum: 1,
        pageSize: 10,
    };
    // 差异查询表单
    const diffQueryForm = reactive({ ...diffQueryFormState });
    // 差异表格加载loading
    const diffTableLoading = ref(false);
    // 差异表格数据
    const diffTableData = ref([]);
    // 差异总数
    const diffTotal = ref(0);

    // 打开差异明细：按批次查询
    function openDiffModal(record) {
        currentBatch.value = { ...record };
        Object.assign(diffQueryForm, diffQueryFormState);
        diffQueryForm.batchId = record.id;
        diffModalVisible.value = true;
        queryDiffData();
    }

    function onDiffSearch() {
        diffQueryForm.pageNum = 1;
        queryDiffData();
    }

    // 查询差异明细
    async function queryDiffData() {
        diffTableLoading.value = true;
        try {
            let queryResult = await reconApi.diffQueryPage(diffQueryForm);
            diffTableData.value = queryResult.data.list;
            diffTotal.value = queryResult.data.total;
        } catch (e) {
            smartSentry.captureError(e);
        } finally {
            diffTableLoading.value = false;
        }
    }

    // ---------------------------- 差异处理（人工闭环） ----------------------------

    // 当前处理的差异
    const currentDiff = ref({});
    // 处理弹窗可见性
    const handleModalVisible = ref(false);
    // 处理提交loading
    const handleLoading = ref(false);
    // 处理表单：handleStatus 1-已处理 2-已忽略
    const handleForm = reactive({ diffId: undefined, handleStatus: undefined, handleRemark: undefined });

    // 打开处理弹窗（handleStatus 由点击的按钮决定）
    function openHandleModal(record, handleStatus) {
        currentDiff.value = { ...record };
        handleForm.diffId = record.id;
        handleForm.handleStatus = handleStatus;
        handleForm.handleRemark = undefined;
        handleModalVisible.value = true;
    }

    // 提交差异处理：备注必填留痕；全部处理完毕批次自动流转「差异已处理」
    async function submitHandle() {
        if (!handleForm.handleRemark) {
            message.warning('请填写处理备注');
            return;
        }
        handleLoading.value = true;
        try {
            await reconApi.handleDiff({ ...handleForm });
            message.success(handleForm.handleStatus === 1 ? '已标记该差异为「已处理」' : '已忽略该差异');
            handleModalVisible.value = false;
            queryDiffData();
            queryData();
        } catch (e) {
            smartSentry.captureError(e);
        } finally {
            handleLoading.value = false;
        }
    }
</script>

<style lang="less" scoped>
    .recon-run-item {
        flex: 1;
    }

    .recon-run-tip {
        margin-left: 10px;
        color: rgba(0, 0, 0, 0.45);
        font-size: 12px;
    }

    .recon-diff-count {
        color: #cf1322;
        font-weight: 600;
    }

    .recon-handle-desc {
        margin-bottom: 12px;
    }
</style>
