package com.locallife.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.locallife.dto.LoginFormDTO;
import com.locallife.dto.Result;
import com.locallife.entity.User;

import javax.servlet.http.HttpSession;

public interface IUserService extends IService<User> {

    Result sendCode(String phone, HttpSession session);

    Result login(LoginFormDTO loginForm, HttpSession session);

    Result sign();

    Result signMonthCount();

    Result signMonthContinuousCount();
}
