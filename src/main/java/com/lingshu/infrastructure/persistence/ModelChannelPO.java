package com.lingshu.infrastructure.persistence;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/** model_channels 持久化对象。 */
@Data
@TableName("model_channels")
public class ModelChannelPO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String channelName;
    private String provider;
    private String modelName;
    private String baseUrl;
    private String apiKeyCipher;
    @TableField("cost_per_1k")
    private BigDecimal costPer1k;
    private Integer avgLatencyMs;
    private Integer priority;
    private Integer enabled;
    private LocalDateTime createdAt;
}
