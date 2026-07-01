package product_verification_system.warehouse.controller;

import product_verification_system.warehouse.dto.CreateUserRequest;
import product_verification_system.warehouse.entity.AppUser;
import product_verification_system.warehouse.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserService userService;

    @PostMapping
    public ResponseEntity<UserSummary> createUser(@RequestBody CreateUserRequest request) {
        AppUser user = userService.createUser(request);
        return ResponseEntity.ok(new UserSummary(user.getUsername(), user.getRole().name()));
    }

    public record UserSummary(String username, String role) {}
}
