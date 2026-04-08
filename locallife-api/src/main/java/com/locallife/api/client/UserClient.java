package com.locallife.api.client;

import com.locallife.api.config.DefaultFeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * OpenFeign客户端
 *
 * @author
 * @date 2023/10/29 16:53
 */
@FeignClient(value = "user-service", configuration = DefaultFeignConfig.class)    // 服务名，配置局部生效
public interface UserClient {

    // // 请求方式、请求路径、请求参数、返回值
    // @GetMapping("/items")
    // List<ItemDTO> queryItemByIds(@RequestParam("ids") Collection<Long> ids);
    @PutMapping("/users/money/deduct")
    public void deductMoney(@RequestParam("pw") String pw, @RequestParam("amount") Integer amount);

    @GetMapping("/user/hi")
    String hi();

}
