package com.locallife.service.impl;
import java.time.LocalDateTime;

import javax.annotation.Resource;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import com.locallife.entity.Voucher;

@SpringBootTest
public class VoucherServiceImplTest {
    @Resource
    private VoucherServiceImpl voucherService;

    @Test
    void testAddSeckillVoucher() {
        // 创建秒杀券
        Voucher voucher = new Voucher();
        voucher.setShopId(1L);
        voucher.setTitle("100元秒杀券");
        voucher.setSubTitle("周末特价");
        voucher.setRules("每人限购一张");
        voucher.setPayValue(10000L);         // 支付金额100元
        voucher.setActualValue(20000L);      // 抵扣金额200元
        voucher.setType(1);                // 优惠券类型：秒杀券
        voucher.setStatus(1);              // 上架状态
        voucher.setStock(100);             // 库存100张
        voucher.setBeginTime(LocalDateTime.now());
        voucher.setEndTime(LocalDateTime.now().plusDays(1));    // 有效期1天
        voucher.setCreateTime(LocalDateTime.now());
        voucher.setUpdateTime(LocalDateTime.now());

        // 保存秒杀券
        voucherService.addSeckillVoucher(voucher);
    }
}
