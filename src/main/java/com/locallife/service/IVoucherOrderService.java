package com.locallife.service;

import com.locallife.dto.Result;
import com.locallife.entity.VoucherOrder;
import com.baomidou.mybatisplus.extension.service.IService;

public interface IVoucherOrderService extends IService<VoucherOrder> {

    void createVoucherOrder(VoucherOrder voucherOrder);

    Result seckillVoucher(Long voucherId);

}
