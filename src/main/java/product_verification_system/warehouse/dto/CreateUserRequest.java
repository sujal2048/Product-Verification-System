package product_verification_system.warehouse.dto;

import product_verification_system.warehouse.entity.Role;

public record CreateUserRequest(String username, String password, Role role) {}
