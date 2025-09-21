package com.locallife.service.impl;

import com.locallife.dto.Result;
import com.locallife.dto.UserDTO;
import com.locallife.entity.Follow;
import com.locallife.mapper.FollowMapper;
import com.locallife.service.IFollowService;
import com.locallife.utils.UserHolder;

import cn.hutool.core.bean.BeanUtil;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import javax.annotation.Resource;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private UserServiceImpl userService;

    @Override
    public Result follow(Long followUserId, Boolean isFollow) {
        // 获取用户id
        Long userId = UserHolder.getUser().getId();
        String key = "follows:" + userId;
        // 判断是否关注
        if (isFollow) {
            // 关注，新增数据
            Follow follow = new Follow();
            follow.setUserId(userId);
            follow.setFollowUserId(followUserId);
            boolean isSuccess = save(follow);
            if (isSuccess) {
                // 把关注用户的id，放入redis的set集合 sadd（方便求交集，共同关注）
                stringRedisTemplate.opsForSet().add(key, followUserId.toString());
            }
        } else {
            // 取关，删除数据
            boolean isSuccess = remove(new QueryWrapper<Follow>()
                    .eq("user_id", userId)
                    .eq("follow_user_id", followUserId));
            if (isSuccess) {
                // 把关注用户的id，从redis的set集合中移除
                stringRedisTemplate.opsForSet().remove(key, followUserId.toString());
            }
        }
        return Result.ok();
    }

    @Override
    public Result isFollow(Long followUserId) {
        // 获取用户id
        Long userId = UserHolder.getUser().getId();
        // 查询是否关注
        Boolean isMember = stringRedisTemplate.opsForSet().isMember("follows:" + userId, followUserId.toString());
        return Result.ok(isMember);
    }

    /**
     * 共同关注
     *
     * @param id 用户id
     * @return 共同关注列表
     */
    @Override
    public Result followCommons(Long id) {
        // 获取用户id
        Long userId = UserHolder.getUser().getId();
        String key = "follows:" + userId;
        String key2 = "follows:" + id;
        // 求交集
        Set<String> intersect = stringRedisTemplate.opsForSet().intersect(key, key2);
        if (intersect == null || intersect.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        // 解析id
        List<Long> ids = intersect.stream().map(Long::valueOf).toList();
        // 查询用户
        List<UserDTO> follows = userService.listByIds(ids).stream().map(user -> BeanUtil.copyProperties(user, UserDTO.class)).toList();
        return Result.ok(follows);
    }
}
