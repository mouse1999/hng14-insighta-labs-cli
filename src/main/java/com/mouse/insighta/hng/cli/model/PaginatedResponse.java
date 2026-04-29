package com.mouse.insighta.hng.cli.model;


import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class PaginatedResponse<T> {
    private String status;
    private int page;
    private int limit;
    private long total;

    @JsonProperty("total_pages")
    private int totalPages;

    private Map<String, String> links;
    private List<T> data;
}
