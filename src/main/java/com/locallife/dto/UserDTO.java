package com.locallife.dto;

import java.util.HashMap;
import java.util.Map;

import lombok.Data;

@Data
public class UserDTO {
    private Long id;
    private String nickName;
    private String icon;

    public static Map<String, String> userToMap(UserDTO userDTO) {
        Map<String, String> map = new HashMap<>();
        map.put("id", userDTO.getId().toString());
        map.put("nickName", userDTO.getNickName());
        map.put("icon", userDTO.getIcon());
        return map;
    }
}
