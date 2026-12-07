package com.lingshu.application.filter;

import com.lingshu.domain.model.ExecutionContext;
import com.lingshu.domain.model.UnifiedChatRequest;

/** 责任链基类：鉴权 -> 限流 -> 敏感词，可插拔串联，命中即短路。 */
public abstract class AbstractRequestHandler {

    private AbstractRequestHandler next;

    public AbstractRequestHandler setNext(AbstractRequestHandler next) {
        this.next = next;
        return next;
    }

    public AbstractRequestHandler next() {
        return next;
    }

    public void handle(UnifiedChatRequest request, ExecutionContext ctx) {
        doHandle(request, ctx);
        if (next != null) {
            next.handle(request, ctx);
        }
    }

    protected abstract void doHandle(UnifiedChatRequest request, ExecutionContext ctx);

    /** 责任链内统一携带 HTTP 状态码的业务异常。 */
    public static class ApiException extends RuntimeException {

        private final int status;

        public ApiException(int status, String message) {
            super(message);
            this.status = status;
        }

        public int getStatus() {
            return status;
        }
    }
}
