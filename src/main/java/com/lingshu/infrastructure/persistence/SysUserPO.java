package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** sys_users 持久化对象。 */
@Data
@TableName("sys_users")
public class SysUserPO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String apiToken;
    private String role;
    private Integer enabled;
    private LocalDateTime createdAt;
}
