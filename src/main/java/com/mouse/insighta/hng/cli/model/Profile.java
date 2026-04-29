package com.mouse.insighta.hng.cli.model;


import lombok.Data;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
public class Profile {
    private UUID id;
    private String name;
    private String gender;

    @JsonProperty("gender_probability")
    private Double genderProbability;

    private Integer age;

    @JsonProperty("age_group")
    private String ageGroup;

    @JsonProperty("country_id")
    private String countryId;

    @JsonProperty("country_name")
    private String countryName;

    @JsonProperty("country_probability")
    private Double countryProbability;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;
}
