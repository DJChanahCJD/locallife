package com.locallife.service;

import com.locallife.dto.Result;
import com.locallife.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;

public interface IBlogService extends IService<Blog> {

    Result queryBlogById(Long id);

    Result likeBlog(Long id);

    Result saveBlog(Blog blog);

    Result queryMyBlog(Integer current);

    Result queryHotBlog(Integer current);

    Result queryBlogLikes(Long id);

    Result queryBlogByUserId(Long userId, Integer current);

    Result queryBlogOfFollow(Long max, Integer offset);

}
