package com.locallife.service.impl;

import com.locallife.dto.Result;
import com.locallife.entity.Shop;
import com.locallife.mapper.ShopMapper;
import com.locallife.service.IShopService;
import com.locallife.service.CacheService;
import com.locallife.utils.CacheClient;
import com.locallife.utils.RedisConstants;
import com.locallife.utils.SystemConstants;

import cn.hutool.core.util.StrUtil;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.annotation.Resource;

import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private CacheClient cacheClient;
    @Resource
    private CacheService cacheService;

    @Override
    public Result queryShopById(Long id) {
        // 使用多级缓存查询（L1: Caffeine本地缓存, L2: Redis分布式缓存）
        // 对于普通店铺信息，使用普通缓存策略
        Shop shop = cacheService.query(RedisConstants.CACHE_SHOP_KEY, id, Shop.class, this::getById, RedisConstants.CACHE_SHOP_TTL);
        
        // 如果是热门店铺，可以使用热点缓存策略（带逻辑过期）
        // Shop shop = cacheService.queryHot(RedisConstants.CACHE_SHOP_KEY, id, Shop.class, this::getById, RedisConstants.CACHE_SHOP_TTL);
        
        // 保留原有的缓存实现作为备选方案
        // 缓存穿透
        // Shop shop = cacheClient.
        //     queryWithPassThrough(RedisConstants.CACHE_SHOP_KEY, id, Shop.class, this::getById, RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);
        // 缓存击穿 - 互斥锁
        // Shop shop = cacheClient.
        //     queryWithMutex(RedisConstants.CACHE_SHOP_KEY, RedisConstants.LOCK_SHOP_KEY, id, Shop.class, this::getById, RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);
        // 缓存击穿 - 逻辑过期（无重建缓存操作，只针对临时热点数据）
        // Shop shop = cacheClient.
        //     queryWithLogicalExpire(RedisConstants.CACHE_SHOP_KEY, RedisConstants.LOCK_SHOP_KEY, id, Shop.class, this::getById, RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);

        // 返回
        return Result.ok(shop);
    }

    @Override
    @Transactional
    public Result updateShop(Shop shop) {
        if (shop.getId() == null) {
            return Result.fail("店铺id不能为空");
        }
        // 输出shop
        System.out.println("【shop】:" + shop);
        // 1. 更新数据库
        updateById(shop);
        // 2. 删除多级缓存（同时删除本地缓存和Redis缓存）
        String key = RedisConstants.CACHE_SHOP_KEY + shop.getId();
        cacheService.delete(key);
        // 3. 返回
        return Result.ok();
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        // 1.判断是否需要根据坐标查询
        if (x == null || y == null) {
            // 不需要坐标查询，按数据库查询
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            // 返回数据
            return Result.ok(page.getRecords());
        }

        // 2.计算分页参数
        int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;

        // 3.查询redis、按照距离排序、分页。结果：shopId、distance
        String key = RedisConstants.SHOP_GEO_KEY + typeId;
        GeoResults<GeoLocation<String>> results = stringRedisTemplate.opsForGeo()
                .search(key,
                        GeoReference.fromCoordinate(x, y),
                        new Distance(5000),
                        RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs().includeDistance().limit(end).sortAscending());
        if (results == null) {
            return Result.ok(Collections.emptyList());
        }
        // 4.解析出id
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
        if (list.size() <= from) {
            // 没有下一页了，结束
            return Result.ok(Collections.emptyList());
        }
        // 4.1.截取 from ~ end 的部分
        int size = end - from + 1;
        List<Long> ids = new ArrayList<>(size);
        Map<String, Distance> distanceMap = new HashMap<>(size);
        list.stream().skip(from).forEach(result -> {
            // 4.2.获取店铺id
            String shopIdStr = result.getContent().getName();
            ids.add(Long.valueOf(shopIdStr));
            // 4.3.获取距离
            Distance distance = result.getDistance();
            distanceMap.put(shopIdStr, distance);
        });
        String idStr = StrUtil.join(",", ids);
        // 5.根据id查询Shop
        List<Shop> shops = query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();
        // 5.1 将距离封装进shop
        for (Shop shop : shops) {
            shop.setDistance(distanceMap.get(shop.getId().toString()).getValue());
        }
        // 6.返回
        return Result.ok(shops);
    }

    // // 缓存重建线程池
    // private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);
    // public Result queryWithLogicalExpire(Long id) {
    //     String key = RedisConstants.CACHE_SHOP_KEY + id;
    //     // 1.从redis查询商铺缓存
    //     String shopJson = stringRedisTemplate.opsForValue().get(key);
    //     // 2.判断是否存在
    //     if (StrUtil.isBlank(shopJson)) {
    //         // 3.不存在，直接返回
    //         return Result.fail("店铺不存在！");
    //     }
    //     // 4.命中，需要先把json反序列化为对象
    //     RedisData redisData = JSONUtil.toBean(shopJson, RedisData.class);
    //     Shop shop = JSONUtil.toBean((JSONObject) redisData.getData(), Shop.class);
    //     LocalDateTime expireTime = redisData.getExpireTime();
    //     // 5.判断是否过期
    //     if(expireTime.isAfter(LocalDateTime.now())) {
    //         // 5.1.未过期，直接返回店铺信息
    //         return Result.ok(shop);
    //     }
    //     // 5.2.已过期，需要缓存重建
    //     // 6.缓存重建
    //     // 6.1.获取互斥锁
    //     String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
    //     boolean isLock = tryLock(lockKey);
    //     // 6.2.判断是否获取锁成功
    //     if (isLock){
    //         // 6.3.成功，开启独立线程，实现缓存重建
    //         CACHE_REBUILD_EXECUTOR.submit(() -> {
    //             try {
    //                 this.saveShop2Redis(id, 20L);
    //             } catch (Exception e) {
    //                 throw new RuntimeException(e);
    //             } finally {
    //                 unlock(lockKey);
    //             }
    //         });
    //     }
    //     // 6.4.返回过期的商铺信息
    //     return Result.ok(shop);
    // }
    // public void saveShop2Redis(Long id, Long expireSeconds) {
    //     // 1.查询店铺数据
    //     Shop shop = getById(id);
    //     // 2.封装逻辑过期时间
    //     RedisData redisData = new RedisData();
    //     redisData.setData(shop);
    //     redisData.setExpireTime(LocalDateTime.now().plusSeconds(expireSeconds));
    //     // 3.写入Redis
    //     stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
    // }
}
