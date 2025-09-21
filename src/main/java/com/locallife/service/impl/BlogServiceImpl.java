package com.locallife.service.impl;

import com.locallife.dto.Result;
import com.locallife.dto.ScrollResult;
import com.locallife.dto.UserDTO;
import com.locallife.entity.Blog;
import com.locallife.entity.Follow;
import com.locallife.entity.User;
import com.locallife.mapper.BlogMapper;
import com.locallife.service.IBlogService;
import com.locallife.utils.RedisConstants;
import com.locallife.utils.SystemConstants;
import com.locallife.utils.UserHolder;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import javax.annotation.Resource;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.stereotype.Service;

@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {

    @Resource
    private UserServiceImpl userService;

    @Resource
    private FollowServiceImpl followService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryBlogById(Long id) {
        // 1.查询blog
        Blog blog = getById(id);
        if (blog == null) {
            return Result.fail("博客不存在！");
        }
        // 2.查询blog有关的用户
        this.queryBlogUser(blog);
        // 3.查询blog是否被点赞
        this.isBlogLiked(blog);
        return Result.ok(blog);
    }

    @Override
    public Result queryHotBlog(Integer current) {
        // 根据用户查询
        Page<Blog> page = this.query()
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        // 查询用户
        records.forEach(blog -> {
            this.queryBlogUser(blog);
            this.isBlogLiked(blog);
        });
        return Result.ok(records);
    }

    @Override
    public Result likeBlog(Long id) {
        // 1. 判断用户是否已经点赞
        Long userId = UserHolder.getUser().getId();
        String key = RedisConstants.BLOG_LIKED_KEY + id;
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        if (score != null) {
            // 取消点赞
            boolean isSuccess = this.update()
                    .setSql("liked = liked - 1").eq("id", id).update();
            if (!isSuccess) {
                return Result.fail("取消点赞失败！");
            }
            stringRedisTemplate.opsForZSet().remove(key, userId.toString());
        } else {
            // 点赞
            boolean isSuccess = this.update()
                    .setSql("liked = liked + 1").eq("id", id).update();
            if (!isSuccess) {
                return Result.fail("点赞失败！");
            }
            // 将用户ID存入Redis的sorted set中
            // 时间戳作为score，用于排序，保证点赞顺序，最新的在上面
            stringRedisTemplate.opsForZSet().add(key, userId.toString(), System.currentTimeMillis());
        }
        return Result.ok();
    }

    @Override
    public Result saveBlog(Blog blog) {
        // 获取登录用户
        UserDTO user = UserHolder.getUser();
        blog.setUserId(user.getId());
        // 保存探店博文
        boolean isSuccess = save(blog);
        if (!isSuccess) {
            return Result.fail("新增笔记失败！");
        }
        // 推送笔记给粉丝
        // 查询笔记作者的所有粉丝 select * from tb_follow where follow_user_id = ?
        List<Follow> followers = followService.query().eq("follow_user_id", user.getId()).list();
        for (Follow follower : followers) {
            // 推送
            Long followerId = follower.getUserId();
            String key = RedisConstants.FEED_KEY + followerId;
            stringRedisTemplate.opsForZSet().add(key, blog.getId().toString(), System.currentTimeMillis());
        }
        // 返回id
        return Result.ok(blog.getId());
    }

    /**
     * 查询当前用户的博客列表
     *
     * @param current 当前页码
     * @return 返回博客列表结果
     */
    @Override
    public Result queryMyBlog(Integer current) {
        // 获取登录用户
        UserDTO user = UserHolder.getUser();
        // 根据用户查询
        Page<Blog> page = this.query()
                .eq("user_id", user.getId()).page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        return Result.ok(records);
    }

    /**
     * 查询点赞用户
     *
     * @param id 博客id
     *
     */
    @Override
    public Result queryBlogLikes(Long id) {
        // 查询top5的点赞用户 zrange key 0 4
        String key = RedisConstants.BLOG_LIKED_KEY + id;
        Set<String> top5List = stringRedisTemplate.opsForZSet().range(key, 0, 4);
        if (top5List == null || top5List.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        // 解析用户id
        List<Long> ids = top5List.stream().map(Long::valueOf).collect(Collectors.toList());
        String idStr = StrUtil.join(",", ids);
        // 根据id查询用户
        // SELECT * FROM tb_user WHERE id IN (5,1) ORDER BY FIELD(id,5,1)
        List<UserDTO> userDTOS = userService.query()
                .in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list()
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(userDTOS);
    }

    private void isBlogLiked(Blog blog) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            // 用户未登录，无需查询是否点赞
            return;
        }
        Long userId = user.getId();
        String key = RedisConstants.BLOG_LIKED_KEY + blog.getId();
        // 查询用户是否点赞
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        blog.setIsLike(score != null);
    }

    private void queryBlogUser(Blog blog) {
        Long userId = blog.getUserId();
        User user = userService.getById(userId);
        blog.setName(user.getNickName());
        blog.setIcon(user.getIcon());
    }

    /**
     * 根据用户id查询博客
     *
     * @param userId 用户id
     * @param current 当前页码
     * @return 返回博客列表结果
     */
    @Override
    public Result queryBlogByUserId(Long userId, Integer current) {
        // 根据用户查询
        Page<Blog> page = this.query()
                .eq("user_id", userId).page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        records.forEach(blog -> {
            this.queryBlogUser(blog);
            this.isBlogLiked(blog);
        });
        return Result.ok(records);
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        // 1.获取当前用户
        Long userId = UserHolder.getUser().getId();
        // 2. 查询收件箱 ZREVRANGEBYSCORE key Max Min LIMIT offset count
        String key = RedisConstants.FEED_KEY + userId;
        // 3. 解析数据，获取id 和 score（time）
        Set<TypedTuple<String>> blogIds = stringRedisTemplate.opsForZSet().reverseRangeByScoreWithScores(key, 0, max, offset, 2);
        if (blogIds == null || blogIds.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        // 4. 非空，提取blogId，并且转换
        List<Long> ids = new ArrayList<>(blogIds.size());
        long minTime = 0;
        int cnt = 1;    //  即为新的offset
        for (TypedTuple<String> tuple : blogIds) {
            // 4.1 获取id
            ids.add(Long.valueOf(tuple.getValue()));
            // 4.2 获取最小分数（时间）
            long time = tuple.getScore().longValue();
            if (time == minTime) {
                cnt++;
            } else {
                cnt = 1;
                minTime = time;
            }
        }

        // 4. 根据id查询blog
        String idStr = StrUtil.join(",", ids);
        List<Blog> blogs = this.query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();  //  按照id原来的顺序返回
        // 5. 循环遍历，封装
        for (Blog blog : blogs) {
            // 查询blog有关的用户
            this.queryBlogUser(blog);
            // 查询blog是否被点赞
            this.isBlogLiked(blog);
        }
        // 7. 返回
        ScrollResult r = new ScrollResult();
        r.setList(blogs);
        r.setOffset(cnt);
        r.setMinTime(minTime);
        return Result.ok(r);
    }
}
