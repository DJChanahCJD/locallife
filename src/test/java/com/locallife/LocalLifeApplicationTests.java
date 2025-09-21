package com.locallife;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import javax.annotation.Resource;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.locallife.entity.Shop;
import com.locallife.service.IShopService;
import com.locallife.utils.RedisConstants;
import com.locallife.utils.RedisIdWorker;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;


@Slf4j
@SpringBootTest
class LocalLifeApplicationTests {

    @Resource   
    private RedisIdWorker redisIdWorker;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private IShopService shopService;

    private ExecutorService es = Executors.newFixedThreadPool(500);

    @Test
    void testIdWorker() throws InterruptedException{
        CountDownLatch latch = new CountDownLatch(300); // 300个线程
        Runnable task = () -> {
            for (int i = 0; i < 100; i++) {
                long id = redisIdWorker.nextId("order");
                System.out.println("id = " + id);
            }
            latch.countDown();  //  每执行完一个线程，计数器减一
        };
        long begin = System.currentTimeMillis();    // 开始时间
        for (int i = 0; i < 300; i++) {
            es.submit(task);
        }
        latch.await();  // 等待所有线程执行完
        long end = System.currentTimeMillis();  // 结束时间
        System.out.println("time = " + (end - begin));
    }

    /**
     * 将店铺地理信息按类型存入Redis
     * 使用pipeline批量写入提高性能
     */
    @Test
    void loadShopData() {
        try {
            // 1. 查询店铺信息
            List<Shop> shops = shopService.list();
            // 2. 分组，按照typeId分组
            Map<Long, List<Shop>> map = shops.stream().collect(Collectors.groupingBy(Shop::getTypeId));
            // 3. 分批完成写入Redis
            for (Map.Entry<Long, List<Shop>> entry : map.entrySet()) {
                // 3.1. 获取类型id
                Long typeId = entry.getKey();
                String key = RedisConstants.SHOP_GEO_KEY + typeId;
                // 3.2. 获取同类型的店铺的集合
                List<Shop> value = entry.getValue();
                // 3.3. 批量写入Redis GEOADD key 经度 纬度 member
                List<RedisGeoCommands.GeoLocation<String>> locations = new ArrayList<>(value.size());
                for (Shop shop : value) {
                    // 添加地理位置信息
                    locations.add(new RedisGeoCommands.GeoLocation<>(
                        shop.getId().toString(),
                        new Point(shop.getX(), shop.getY())
                    ));
                    
                    // 每500条数据批量写入一次
                    if (locations.size() >= 500) {
                        stringRedisTemplate.opsForGeo().add(key, locations);
                        locations.clear();
                    }
                }
                // 处理剩余数据
                if (!locations.isEmpty()) {
                    stringRedisTemplate.opsForGeo().add(key, locations);
                }
            }
        } catch (Exception e) {
            log.error("店铺地理信息保存失败", e);
            throw e;
        }
    }

    // 测试HLL
    @Test
    void testHyperLogLog() {
        String[] values = new String[1000];
        int j = 0;
        for (int i = 0; i < 1000000; i++) {
            j = i % 1000;
            values[j] = "user_" + i;
            if (j == 999) {
                // 每1000条数据，写入一次
                stringRedisTemplate.opsForHyperLogLog().add("hl1", values);
            }
        }
        // 统计数量
        Long count = stringRedisTemplate.opsForHyperLogLog().size("hl1");
        System.out.println("count = " + count);
    }
}
