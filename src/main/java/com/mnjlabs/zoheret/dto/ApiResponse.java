package com.mnjlabs.zoheret.dto;

/** Envelope for every write; reads return the resource directly. */
public record ApiResponse<T>(boolean success, String message, T data) {

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data);
    }
}
