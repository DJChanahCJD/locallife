-- 比较线程标识与锁中的标识是否一致，lua脚本数组下标从1开始
-- KEYS[1] 锁的key
-- ARGV[1] 线程标识
local key = KEYS[1]
local threadId = ARGV[1]

if (redis.call('get', key) == threadId) then
    -- 一致则释放锁
    return redis.call('del', key)
end
return 0    -- 不一致则返回0