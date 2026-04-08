package com.locallife.api.client;

import com.locallife.api.config.DefaultFeignConfig;
import com.locallife.api.dto.ItemDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Collection;
import java.util.List;

/**
 * OpenFeign客户端
 *
 * @author
 * @date 2023/10/29 16:53
 */
@FeignClient(
        value = "cart-service",
        configuration = DefaultFeignConfig.class
)    // 服务名，配置局部生效
public interface CartClient {

    @DeleteMapping("/carts")
    void deleteCartItemByIds(@RequestParam("ids") Collection<Long> ids);

    @GetMapping("/carts/hi")
    String hi();
}
