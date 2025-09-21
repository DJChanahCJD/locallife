package com.locallife.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.locallife.entity.Voucher;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface VoucherMapper extends BaseMapper<Voucher> {

    List<Voucher> queryVoucherOfShop(@Param("shopId") Long shopId);
}
