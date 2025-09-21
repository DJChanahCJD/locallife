package com.locallife.service;

import com.locallife.dto.Result;
import com.locallife.entity.Voucher;
import com.baomidou.mybatisplus.extension.service.IService;

public interface IVoucherService extends IService<Voucher> {

    Result queryVoucherOfShop(Long shopId);

    Result addSeckillVoucher(Voucher voucher);
}
