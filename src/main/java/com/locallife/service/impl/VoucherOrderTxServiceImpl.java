package com.locallife.service.impl;

import com.locallife.entity.VoucherOrder;
import com.locallife.mapper.VoucherOrderMapper;
import com.locallife.service.ISeckillVoucherService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;

/**
 * 订单事务处理服务
 */
@Slf4j
@Service
public class VoucherOrderTxServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> {
    
    @Resource
    private ISeckillVoucherService seckillVoucherService;
    
    /**
     * 创建优惠券订单
     * @param voucherOrder 订单信息
     */
    @Transactional
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        // 4.1 判断用户是否购买过
        Long userId = voucherOrder.getUserId();
        Long voucherId = voucherOrder.getVoucherId();
        int count = query().eq("user_id", userId).eq("voucher_id", voucherId).count();
        if (count > 0) {
            // 用户已经购买过
            log.error("用户 {} 重复下单", userId);
            return;
        }
        // 5. 扣减库存
        boolean success = seckillVoucherService.update()
            .setSql("stock = stock - 1") // set stock = stock - 1
            .eq("voucher_id", voucherId).gt("stock", 0) // where id = ? and stock > 0，乐观锁
            .update();
        if (!success) {
            // 扣减失败
            log.error("库存不足！");
            return;
        }
       
        save(voucherOrder); 
    }
}