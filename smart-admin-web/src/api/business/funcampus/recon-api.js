/**
 * 对账管理 api 封装（管理端）
 *
 * @Author:    akkkka114514
 * @Date:      2026-10-16 10:00:00
 * @Copyright  akkkka114514
 */
import { postRequest } from '/@/lib/axios';

export const reconApi = {

  /**
   * 手动对账（指定日期补对，不允许晚于今天）  @author  akkkka114514
   */
  runManual: (param) => {
    return postRequest('/backend/recon/runManual', param);
  },

  /**
   * 对账批次分页查询（管理端）  @author  akkkka114514
   */
  batchQueryPage: (param) => {
    return postRequest('/backend/recon/batchQueryPage', param);
  },

  /**
   * 对账差异分页查询（按批次查看差异明细）  @author  akkkka114514
   */
  diffQueryPage: (param) => {
    return postRequest('/backend/recon/diffQueryPage', param);
  },

  /**
   * 对账差异处理（已处理/已忽略 + 备注留痕）  @author  akkkka114514
   */
  handleDiff: (param) => {
    return postRequest('/backend/recon/handleDiff', param);
  },

};
