/**
 * 账务查询 api 封装（管理端）
 *
 * @Author:    akkkka114514
 * @Date:      2026-10-16 10:00:00
 * @Copyright  akkkka114514
 */
import { getRequest, postRequest } from '/@/lib/axios';

export const ledgerApi = {

  /**
   * 记账账户列表 + 试算平衡（资产合计==负债合计）  @author  akkkka114514
   */
  accountSummary: () => {
    return getRequest('/backend/ledger/accountSummary');
  },

  /**
   * 记账凭证分页查询（管理端）  @author  akkkka114514
   */
  voucherQueryPage: (param) => {
    return postRequest('/backend/ledger/voucherQueryPage', param);
  },

  /**
   * 记账凭证详情（凭证头 + 借贷分录）  @author  akkkka114514
   */
  voucherDetail: (voucherId) => {
    return getRequest(`/backend/ledger/voucherDetail?voucherId=${voucherId}`);
  },

};
