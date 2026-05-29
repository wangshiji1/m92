package com.distributed.lock.model;

import com.distributed.lock.enums.LockType;
import com.distributed.lock.enums.OperationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OperationLog {

    private String id;

    private String appId;

    private String lockName;

    private String requestId;

    private LockType lockType;

    private OperationType operationType;

    private boolean success;

    private long waitTime;

    private long leaseTime;

    private String errorMessage;

    private String clientIp;

    private Date operationTime;

    private long duration;
}
