package com.distributed.lock.dto;

import com.distributed.lock.enums.LockType;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

@Data
public class LockRequest {

    @NotBlank(message = "锁名称不能为空")
    private String lockName;

    @NotBlank(message = "请求ID不能为空")
    private String requestId;

    @NotNull(message = "锁类型不能为空")
    private LockType lockType = LockType.REENTRANT_LOCK;

    private long waitTime = 3;

    private long leaseTime = 30;
}
