package com.locallife.service.impl;

import com.locallife.entity.UserInfo;
import com.locallife.mapper.UserInfoMapper;
import com.locallife.service.IUserInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements IUserInfoService {

}
