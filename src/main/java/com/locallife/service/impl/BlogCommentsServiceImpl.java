package com.locallife.service.impl;

import com.locallife.entity.BlogComments;
import com.locallife.mapper.BlogCommentsMapper;
import com.locallife.service.IBlogCommentsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements IBlogCommentsService {

}
