package com.example.MyProject.Order.dto;

import com.example.MyProject.Enum.ReturnReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRequestDto {

    @NotNull(message = "Return reason is required")
    private ReturnReason reason;

    @Size(max = 500, message = "Comment must be at most 500 characters")
    private String comment;
}

