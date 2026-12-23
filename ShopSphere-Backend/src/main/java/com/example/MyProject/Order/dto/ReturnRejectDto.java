package com.example.MyProject.Order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRejectDto {

    @NotBlank(message = "Decline reason is required")
    @Size(min = 5, max = 500, message = "Decline reason must be between 5 and 500 characters")
    private String note;
}

