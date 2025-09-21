package com.locallife.controller;

import com.locallife.dto.LoginFormDTO;
import com.locallife.dto.Result;
import com.locallife.dto.UserDTO;
import com.locallife.entity.User;
import com.locallife.entity.UserInfo;
import com.locallife.service.IUserInfoService;
import com.locallife.service.IUserService;
import com.locallife.utils.UserHolder;

import cn.hutool.core.bean.BeanUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.http.HttpSession;

@Slf4j
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    private IUserService userService;

    @Resource
    private IUserInfoService userInfoService;

    /**
     * 发送手机验证码
     */
    @PostMapping("code")
    public Result sendCode(@RequestParam("phone") String phone, HttpSession session) {
        return userService.sendCode(phone, session);
    }

    /**
     * 登录功能
     *
     * @param loginForm 登录参数，包含手机号、验证码；或者手机号、密码
     */
    @PostMapping("/login")
    public Result login(@RequestBody LoginFormDTO loginForm, HttpSession session) {
        return userService.login(loginForm, session);
    }

    /**
     * 登出功能
     *
     * @return 无
     */
    @PostMapping("/logout")
    public Result logout() {
        // TODO 实现登出功能
        return Result.fail("功能未完成");
    }

    @GetMapping("/me")
    public Result me() {
        // 从 ThreadLocal 中获取用户信息
        UserDTO user = UserHolder.getUser();
        if (user != null) {
            // 返回用户信息
            return Result.ok(user);
        }
        return Result.fail("功能未完成");
    }

    @GetMapping("/info/{id}")
    public Result info(@PathVariable("id") Long userId) {
        // 查询详情
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            // 没有详情，应该是第一次查看详情
            return Result.ok();
        }
        info.setCreateTime(null);
        info.setUpdateTime(null);
        // 返回
        return Result.ok(info);
    }

    @GetMapping("/{id}")
    public Result queryUserById(@PathVariable("id") Long userId) {
        // 查询详情
        User user = userService.query().eq("id", userId).one();
        if (user == null) {
            return Result.fail("用户不存在！");
        }
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        // 返回
        return Result.ok(userDTO);
    }

    // 签到功能
    @PostMapping("/sign")
    public Result sign() {
        return userService.sign();
    }

    // 统计本月签到次数
    @GetMapping("/sign/count/month")
    public Result signMonthCount() {
        return userService.signMonthCount();
    }

    // 统计本月连续签到次数
    @GetMapping("/sign/count/month/continuous")
    public Result signMonthContinuousCount() {
        return userService.signMonthContinuousCount();
    }
}
