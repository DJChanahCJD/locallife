package com.locallife.service.impl;

import com.locallife.dto.Result;
import com.locallife.entity.VoucherOrder;
import com.locallife.mapper.VoucherOrderMapper;
import com.locallife.service.ISeckillVoucherService;
import com.locallife.service.IVoucherOrderService;
import com.locallife.utils.RedisIdWorker;
import com.locallife.utils.UserHolder;

import cn.hutool.core.bean.BeanUtil;

import com.locallife.utils.RedisConstants;

import lombok.extern.slf4j.Slf4j;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private RedisIdWorker redisIdWorker;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private RedissonClient redissonClient;

    // lua脚本
    // 判断是否有购买资格，并将订单信息放入Stream消息队列中
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    // 用于存储订单信息的阻塞队列
    private static final ExecutorService SECKILL_ORDER_EXECUTOR = Executors.newSingleThreadExecutor();

    // 初始化线程任务
    @PostConstruct
    private void init() {
        // 启动异步线程处理订单
        SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }

    // 线程任务
    private class VoucherOrderHandler implements Runnable {

        @Override
        public void run() {
            while (true) {
                try {
                    // 从消息队列中获取订单信息 XREADGROUP GROUP g1 c1 COUNT 1 BLOCK 2000 STREAMS streams.orders >
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                            StreamOffset.create(RedisConstants.STREAM_ORDER_KEY, ReadOffset.lastConsumed())
                    );
                    // 判断是否获取到消息
                    if (list == null || list.isEmpty()) {
                        // 获取失败，继续下一次循环
                        continue;
                    }
                    // 解析数据
                    MapRecord<String, Object, Object> record = list.get(0);
                    Map<Object, Object> value = record.getValue();    //  取出消息中的订单信息
                    // 转为订单对象
                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(value, new VoucherOrder(), true);

                    // 处理订单
                    handleVoucherOrder(voucherOrder);
                    // 获取成功后ACK： SACK streams.order g1 id
                    stringRedisTemplate.opsForStream().acknowledge(RedisConstants.STREAM_ORDER_KEY, "g1", record.getId());
                } catch (Exception e) {
                    log.error("处理订单异常", e);
                    handlePendingList();    //  处理异常订单
                }
            }
        }
    }

    private void handlePendingList() {
        while (true) {
            try {
                // 从消息队列中获取订单信息 XREADGROUP GROUP g1 c1 COUNT 1 BLOCK 2000 STREAMS streams.order >
                List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                        Consumer.from("g1", "c1"),
                        StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                        StreamOffset.create(RedisConstants.STREAM_ORDER_KEY, ReadOffset.lastConsumed())
                );
                // 判断是否获取到消息
                if (list == null || list.isEmpty()) {
                    // 获取失败，说明pending-list中没有异常消息，结束循环
                    break;
                }
                // 解析数据
                MapRecord<String, Object, Object> record = list.get(0);
                Map<Object, Object> value = record.getValue();    //  取出消息中的订单信息
                // 转为订单对象
                VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(value, new VoucherOrder(), true);

                // 处理订单
                handleVoucherOrder(voucherOrder);
                // 获取成功后ACK： SACK streams.order g1 id
                stringRedisTemplate.opsForStream().acknowledge(RedisConstants.STREAM_ORDER_KEY, "g1", record.getId());
            } catch (Exception e) {
                log.error("处理pending订单异常", e);
                // 则休眠
                try {
                    Thread.sleep(1000);   //  休眠1秒
                } catch (InterruptedException e1) {
                    e1.printStackTrace();
                }
            }
        }
    }

    @Resource
    private VoucherOrderTxServiceImpl voucherOrderTxService;

    private void handleVoucherOrder(VoucherOrder voucherOrder) {
        // 获取用户
        Long userId = voucherOrder.getUserId();
        RLock lock = redissonClient.getLock(RedisConstants.LOCK_ORDER_KEY + userId);
        boolean isLock = lock.tryLock();    //  加锁，设置过期时间为30秒
        // 加锁失败
        if (!isLock) {
            // 获取锁失败，返回错误或者重试
            log.error("获取锁失败！");
            return;
        }
        try {
            // 调用事务服务处理订单
            voucherOrderTxService.createVoucherOrder(voucherOrder);
        } finally {
            lock.unlock();    //  释放锁
        }
    }

    @Override
    public Result seckillVoucher(Long voucherId) {
        // 1. 执行lua脚本，判断是否有购买秒杀券资格（库存不足/重复购买）
        Long userId = UserHolder.getUser().getId();
        Long orderId = redisIdWorker.nextId("order");
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(), //    传入空列表， 因为key都在lua脚本中
                voucherId.toString(), userId.toString(), orderId.toString()
        );
        // 2. 判断结果是否为 0, 为 0 表示库存充足
        int r = result.intValue();
        if (r != 0) {
            // 不为 0 表示库存不足
            return Result.fail(r == 1 ? "库存不足" : "不能重复购买");   //    1 表示库存不足， 2 表示不能重复购买
        }
        // // 3. 创建订单
        // VoucherOrder voucherOrder = new VoucherOrder();
        // voucherOrder.setId(orderId);
        // voucherOrder.setUserId(userId);
        // voucherOrder.setVoucherId(voucherId);
        // // 3.1 将优惠券id和用户id封装后存入阻塞队列
        // proxy = (IVoucherOrderService) AopContext.currentProxy();   //  获取当前代理对象
        // orderTasks.add(voucherOrder);

        return Result.ok(orderId);
    }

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

    // @Override
    // public Result seckillVoucher(Long voucherId) {
    //     // 1. 查询优惠券
    //     SeckillVoucher voucher = seckillVoucherService.getById(voucherId);
    //     // 判断优惠券是否存在
    //     if (voucher == null) {
    //         log.error("优惠券不存在！");
    //         return Result.fail("优惠券不存在！");
    //     }
    //     // 2. 判断秒杀是否开始
    //     if (voucher.getBeginTime().isAfter(LocalDateTime.now())) {
    //         log.error("秒杀尚未开始！");
    //         return Result.fail("秒杀尚未开始！");
    //     }
    //     // 3. 判断秒杀是否已经结束
    //     if (voucher.getEndTime().isBefore(LocalDateTime.now())) {
    //         log.error("秒杀已经结束！");
    //         return Result.fail("秒杀已经结束！");
    //     }
    //     // 4. 判断库存是否充足
    //     if (voucher.getStock() < 1) {
    //         return Result.fail("库存不足！");
    //     }
    //     // 一人一单
    //     Long userId = UserHolder.getUser().getId();
    //     // SimpleRedisLock lock = new SimpleRedisLock("order:" + userId, stringRedisTemplate);
    //     // boolean isLock = lock.tryLock(120);    //  加锁，设置过期时间为120秒
    //     RLock lock = redissonClient.getLock("lock:order:" + userId);
    //     boolean isLock = lock.tryLock();    //  加锁，设置过期时间为30秒
    //     // 加锁失败
    //     if (!isLock) {
    //         // 获取锁失败，返回错误或者重试
    //         log.error("获取锁失败！");
    //         return Result.fail("请勿重复下单");
    //     }
    //     try {
    //         // 获取代理对象（事务）
    //         IVoucherOrderService proxy = (IVoucherOrderService) AopContext.currentProxy();
    //         return proxy.createVoucherOrder(voucherId);
    //     } finally {
    //         lock.unlock();    //  释放锁
    //     }
    // }
}
