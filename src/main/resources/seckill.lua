-- 秒杀脚本

-- 1. 参数列表
-- 1.1. 优惠券ID
local voucherId = ARGV[1]
-- 1.2. 用户ID
local userId = ARGV[2]
-- 1.3 订单ID
local id = ARGV[3]

-- 2. 数据key
-- 2.1. 库存key
local stockKey = 'seckill:stock:' .. voucherId
-- 2.2. 订单key(值为用户ID，用set存储)
local orderKey = 'seckill:order:' .. voucherId

-- 3. 脚本业务
-- 3.1. 判断库存是否充足
local stock = redis.call('get', stockKey)
if not stock then
    return 1
end
if (tonumber(stock) <= 0) then
    -- 3.2. 库存不足，返回1
    return 1
end
-- 3.2. 判断用户是否下单（set）
if (redis.call('sismember', orderKey, userId) == 1) then
    -- 3.3. 用户已经下单，返回2
    return 2
end
-- 3.4. 扣减库存
redis.call('incrby', stockKey, -1)
-- 3.5. 下单（set）
redis.call('sadd', orderKey, userId)
-- 3.5. 发送消息队列 XADD stream.orders * k1 v1 k2 v2
redis.call('xadd', 'stream.orders', '*', 'userId', userId, 'voucherId', voucherId, 'id', id)
-- 3.6. 返回0
return 0