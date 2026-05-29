package com.distributed.lock.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LockResponse<T> {

    private int code;

    private String message;

    private T data;

    public static <T> LockResponse<T> success(T data) {
        return LockResponse.<T>builder()
                .code(200)
                .message("success")
                .data(data)
                .build();
    }

    public static <T> LockResponse<T> success() {
        return LockResponse.<T>builder()
                .code(200)
                .message("success")
                .build();
    }

    public static <T> LockResponse<T> fail(String message) {
        return LockResponse.<T>builder()
                .code(500)
                .message(message)
                .build();
    }

    public static <T> LockResponse<T> fail(int code, String message) {
        return LockResponse.<T>builder()
                .code(code)
                .message(message)
                .build();
    }
}
