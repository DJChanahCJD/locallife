package com.locallife.common.interceptor;

import org.springframework.web.servlet.HandlerInterceptor;

import com.locallife.common.utils.CommonConstants;
import com.locallife.common.utils.UserContext;

import cn.hutool.core.util.StrUtil;

public class AuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(javax.servlet.http.HttpServletRequest request, javax.servlet.http.HttpServletResponse response, Object handler) throws Exception {
        String userId = request.getHeader(CommonConstants.USER_ID);
        if (StrUtil.isNotBlank(userId)) {   //  如果有用户信息
            UserContext.setUser(Long.valueOf(userId));  //    保存用户信息
        }
        return true;
    }

    @Override
    public void afterCompletion(javax.servlet.http.HttpServletRequest request, javax.servlet.http.HttpServletResponse response, Object handler, Exception ex) throws Exception {
        UserContext.removeUser();   //    移除用户信息
    }
}
