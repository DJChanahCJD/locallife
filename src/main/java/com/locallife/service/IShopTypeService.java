package com.locallife.service;

import com.locallife.dto.Result;
import com.locallife.entity.ShopType;
import com.baomidou.mybatisplus.extension.service.IService;

public interface IShopTypeService extends IService<ShopType> {

    Result queryTypeList();

}
