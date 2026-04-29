package com.mouse.insighta.hng.cli.model;


import lombok.Data;

@Data
public class ErrorResponse {
    private String status;
    private String message;
}
