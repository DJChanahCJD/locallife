package com.locallife.common.dto;

import lombok.Data;

import java.util.List;

/*
 * Redis order set分页查询结果
 */
@Data
public class ScrollResult {
    private List<?> list;
    private Long minTime;
    private Integer offset;
}