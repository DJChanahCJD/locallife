package com.locallife.service.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.locallife.dto.Result;
import com.locallife.entity.ShopType;
import com.locallife.mapper.ShopTypeMapper;
import com.locallife.service.IShopTypeService;
import com.locallife.utils.RedisConstants;

import cn.hutool.json.JSONUtil;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.annotation.Resource;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryTypeList() {
        // 1. 先查Redis缓存
        String key = RedisConstants.CACHE_SHOP_TYPE_KEY;
        String shopTypeListJson = stringRedisTemplate.opsForValue().get(key);
        // 2. 判断是否存在
        if (CharSequenceUtil.isNotBlank(shopTypeListJson)) {
            // 3. 存在，直接返回
            List<ShopType> shopTypeList = JSONUtil.toList(shopTypeListJson, ShopType.class);
            return Result.ok(shopTypeList);
        }
        // 4. 不存在，根据数据库查询
        List<ShopType> shopTypeList = query().orderByAsc("sort").list();
        // 5. 存入Redis
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(shopTypeList), RedisConstants.CACHE_SHOP_TYPE_TTL, TimeUnit.MINUTES);
        // 6. 返回
        return Result.ok(shopTypeList);
    }

}
