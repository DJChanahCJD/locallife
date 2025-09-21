package com.locallife.controller;


import com.locallife.dto.Result;
import com.locallife.entity.Blog;
import com.locallife.service.IBlogService;

import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

@RestController
@RequestMapping("/blog")
public class BlogController {

    @Resource
    private IBlogService blogService;

    @PostMapping
    public Result saveBlog(@RequestBody Blog blog) {
        return blogService.saveBlog(blog);
    }

    @PutMapping("/like/{id}")
    public Result likeBlog(@PathVariable("id") Long id) {
        // 修改点赞数量
        // 用Redis的set集合来保存点赞用户
        return blogService.likeBlog(id);
    }

    // 查询点赞数量
    @GetMapping("likes/{id}")
    public Result queryBlogLikes(@PathVariable("id") Long id) {
        return blogService.queryBlogLikes(id);
    }

    @GetMapping("/of/me")
    public Result queryMyBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogService.queryMyBlog(current);
    }

    @GetMapping("of/follow")
    public Result queryBlogOfFollow(
            @RequestParam(value = "lastId", defaultValue = "0") Long max,           //  上次查询的最大id，即为分页查询的起点
            @RequestParam(value = "offset", defaultValue = "0") Integer offset) {   //  偏移量，即为上次查询中最小score的数量
        return blogService.queryBlogOfFollow(max, offset);
    }

    @GetMapping("/of/user")
    public Result queryBlogByUserId(
            @RequestParam("id") Long userId,
            @RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogService.queryBlogByUserId(userId, current);
    }

    @GetMapping("/hot")
    public Result queryHotBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogService.queryHotBlog(current);
    }

    @GetMapping("/{id}")
    public Result queryBlogById(@PathVariable("id") Long id) {
        return blogService.queryBlogById(id);
    }
}
