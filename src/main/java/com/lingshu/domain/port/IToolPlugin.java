package com.lingshu.domain.port;

import java.util.Map;

/** 外部工具端口：本地替身与外部 HTTP 插件签名一致。 */
public interface IToolPlugin {

    String toolName();

    String invoke(Map<String, Object> args);
}
