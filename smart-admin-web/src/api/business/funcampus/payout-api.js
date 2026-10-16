/**
 * 打款管理 api 封装（管理端）
 *
 * @Author:    akkkka114514
 * @Date:      2026-10-16 10:00:00
 * @Copyright  akkkka114514
 */
import { getRequest, postRequest } from '/@/lib/axios';

export const payoutApi = {

  /**
   * 手动发起打款（金额不填=按可结算余额全额打款）  @author  akkkka114514
   */
  run: (param) => {
    return postRequest('/backend/payout/run', param);
  },

  /**
   * 打款单分页查询（管理端）  @author  akkkka114514
   */
  queryPage: (param) => {
    return postRequest('/backend/payout/queryPage', param);
  },

  /**
   * 各主体可结算余额列表（发起打款弹窗：选主体 + 展示可打款上限）  @author  akkkka114514
   */
  payeeBalanceList: () => {
    return getRequest('/backend/payout/payeeBalanceList');
  },

};
