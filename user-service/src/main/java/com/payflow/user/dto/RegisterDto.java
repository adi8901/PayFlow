package com.payflow.user.dto;

import com.payflow.user.model.Role;
import lombok.Data;

@Data
public class RegisterDto {
    private String username;
    private String password;
    private String email;
    private Role role;
}
