package com.locallife.api.fallback;

import java.util.Collection;
import java.util.List;

import org.springframework.cloud.openfeign.FallbackFactory;

import com.locallife.api.client.ItemClient;
import com.locallife.api.dto.ItemDTO;
import com.locallife.api.dto.OrderDetailDTO;
import com.locallife.common.utils.CollUtils;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ItemClientFallback implements FallbackFactory<ItemClient> {

    @Override
    public ItemClient create(Throwable cause) {
        return new ItemClient() {

            @Override
            public List<ItemDTO> queryItemByIds(Collection<Long> ids) {
                log.error("查询商品信息失败", cause);
                return CollUtils.emptyList();
            }

            @Override
            public void deductStock(List<OrderDetailDTO> items) {
                log.error("扣减库存失败", cause);
                throw new RuntimeException("扣减库存失败");
            }

            @Override
            public String hi() {
                // TODO Auto-generated method stub
                throw new UnsupportedOperationException("Unimplemented method 'hi'");
            }
        };
    }

}
